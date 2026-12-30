// PRISM adapter for OpenCode (V2 plugin API).
//
// PRISM's upstream harnesses (Claude Code, Cursor, Codex, Copilot, Antigravity)
// are not OpenCode, so prism.yml carries no `harness:` key and the doctor
// reports "no harness adapter selected". This plugin is the local adapter: it
// translates OpenCode tool/session events into the canonical payloads the
// harness-agnostic gate scripts in .prism/verify/ already read, runs them,
// and surfaces a failing gate back to the agent as an error (edit/push) or a
// follow-up prompt (turn end). One translation here, no copy of the engine.
import { Plugin } from "@opencode/plugin"
import { spawn } from "node:child_process"
import { existsSync } from "node:fs"
import * as path from "node:path"
import process from "node:process"

const EDIT_TOOLS = new Set(["edit", "write", "patch", "apply_patch", "create"])
const SHELL_TOOLS = new Set(["bash", "shell", "executor", "terminal", "exec"])
const PROTECTED_PREFIXES = [".prism/", ".opencode/plugins/prism/"]
const PROTECTED_FILES = new Set([
  "prism",
  "prism.cmd",
  ".editorconfig",
  "ktlint-baseline.xml",
  ".prism/prism.yml",
])
const MAX_TURN_BLOCKS = 3

function normalize(p: string): string {
  return p.replace(/\\/g, "/").replace(/\/+$/, "")
}

function relativeTo(root: string, p: string): string {
  const abs = path.isAbsolute(p) ? p : path.join(root, p)
  const rel = path.relative(root, abs)
  return rel.startsWith("..") ? p : rel.replace(/\\/g, "/")
}

function isProtected(root: string, p: string): boolean {
  const rel = normalize(relativeTo(root, p))
  return PROTECTED_FILES.has(rel) || PROTECTED_PREFIXES.some((pre) => rel.startsWith(pre))
}

function findShell(): string {
  const candidates = [
    process.env.PRISM_SH,
    "C:\\Program Files\\Git\\bin\\sh.exe",
    "C:\\Program Files\\Git\\usr\\bin\\sh.exe",
    "sh",
  ]
  for (const c of candidates) {
    if (c && (c === "sh" || path.isAbsolute(c) && existsSync(c))) return c
  }
  return "sh"
}

interface GateResult {
  code: number
  stdout: string
  stderr: string
}

function runGate(root: string, shell: string, script: string, payload: string): Promise<GateResult> {
  return new Promise((resolve) => {
    const child = spawn(shell, [path.join(root, ".prism", "verify", script)], {
      cwd: root,
      windowsHide: true,
    })
    let stdout = ""
    let stderr = ""
    child.stdout.on("data", (d) => (stdout += d.toString()))
    child.stderr.on("data", (d) => (stderr += d.toString()))
    child.on("error", (err) => resolve({ code: 2, stdout, stderr: `prism plugin: could not run ${script}: ${err}` }))
    child.on("close", (code) => resolve({ code: code ?? 2, stdout, stderr }))
    child.stdin.end(payload)
  })
}

function filesFromInput(input: any): string[] {
  const out: string[] = []
  const push = (v: unknown) => {
    if (typeof v === "string" && v && !out.includes(v)) out.push(v)
  }
  if (!input || typeof input !== "object") return out
  push(input.filePath)
  push(input.path)
  push(input.file_path)
  if (Array.isArray(input.filePaths)) input.filePaths.forEach(push)
  if (Array.isArray(input.changes)) {
    for (const c of input.changes) push(c?.filePath ?? c?.path ?? c?.file_path)
  }
  for (const key of ["patch", "text", "input"]) {
    const text = input[key]
    if (typeof text === "string" && text.includes("***")) {
      for (const m of text.matchAll(/^\*\*\* (?:Update File|Add File|Move to): (.+?)\s*$/gm)) push(m[1])
    }
  }
  return out
}

function commandFromInput(input: any): string | null {
  if (!input || typeof input !== "object") return null
  const cmd = input.command ?? input.cmd
  return typeof cmd === "string" && cmd ? cmd : null
}

export default Plugin.define({
  id: "prism",
  async setup(ctx) {
    const root = normalize(ctx.location.directory)
    const shell = findShell()
    const turnAttempts = new Map<string, number>()
    const controller = new AbortController()

    // --- protect: ask before an edit tool touches a protected file ---------
    await ctx.permission.hook("evaluate", async (event: any) => {
      if (event.action !== "edit" && event.action !== "write") return
      const resources: string[] = Array.isArray(event.resources) ? event.resources : []
      const hit = resources.find((r) => typeof r === "string" && isProtected(root, r))
      if (hit) {
        event.effect = "ask"
        event.message = `PRISM protected file: ${normalize(relativeTo(root, hit))}. Editing it can weaken a verification gate.`
      }
    })

    // --- commit/push gate: before a shell command, deny by throwing --------
    await ctx.tool.hook("execute.before", async (event: any) => {
      const cmd = commandFromInput(event.input)
      if (!cmd) return
      if (!SHELL_TOOLS.has(event.tool) && !/\bgit\b/.test(cmd)) return
      if (!/\bgit\b[^\n;|&]*\b(push|commit)\b/.test(cmd)) return
      const res = await runGate(root, shell, "push-gate.sh", JSON.stringify({ tool_input: { command: cmd } }))
      if (res.code !== 0) {
        throw new Error(`PRISM ${/\bpush\b/.test(cmd) ? "push" : "commit"} gate blocked this command:\n${res.stderr || res.stdout}`)
      }
    })

    // --- edit gate: after a file-writing tool, throw the finding -----------
    await ctx.tool.hook("execute.after", async (event: any) => {
      if (event.status !== "completed") return
      if (!EDIT_TOOLS.has(event.tool)) return
      const files = filesFromInput(event.input)
      if (files.length === 0) return
      const payload = JSON.stringify({
        tool_input: { file_path: files[0], file_paths: files },
      })
      const res = await runGate(root, shell, "edit-gate.sh", payload)
      if (res.code !== 0) {
        throw new Error(`PRISM edit gate found a problem in the file just written:\n${res.stderr || res.stdout}`)
      }
    })

    // --- turn gate: at session idle, re-prompt with the findings -----------
    void (async () => {
      try {
        for await (const raw of ctx.event.subscribe({ types: ["session.idle"], signal: controller.signal })) {
          const event: any = raw as any
          const sessionID: string | undefined =
            event.sessionID ?? event.sessionId ?? event.properties?.sessionID ?? event.properties?.sessionId
          if (!sessionID) continue
          const dir = event.directory ?? event.location?.directory
          if (typeof dir === "string" && normalize(dir) !== root) continue
          try {
            const session: any = await ctx.session.get({ sessionID })
            if (session?.parentID || session?.parentId) continue // subagent session: no turn gate
          } catch {
            // Unknown session shape: fall through and let the gate decide.
          }
          const attempts = turnAttempts.get(sessionID) ?? 0
          if (attempts >= MAX_TURN_BLOCKS) continue
          const res = await runGate(
            root,
            shell,
            "stop-gate.sh",
            JSON.stringify({ stop_hook_active: attempts > 0 }),
          )
          if (res.code === 0) {
            turnAttempts.delete(sessionID)
            continue
          }
          turnAttempts.set(sessionID, attempts + 1)
          await ctx.session.prompt({
            sessionID,
            delivery: "queue",
            text:
              `PRISM turn gate blocked the end of your turn. Fix this, then finish again:\n\n` +
              `${res.stderr || res.stdout}`,
          } as any)
        }
      } catch (err: any) {
        if (err?.name !== "AbortError") console.error("prism plugin: turn-gate subscription ended", err)
      }
    })()

    return () => controller.abort()
  },
})
