# Tasks

## 1. Provider contract and Grok model list

- [ ] 1.1 Add vendor-agnostic `ModelOption(id, displayName)` + `supportedModels`/`defaultModelName` to `SpeechToSpeechProvider` (`livetutor/domain`), verify `.\kotlin.bat check` compiles
- [ ] 1.2 Publish Grok `supportedModels` (`grok-voice-3.0` default, `grok-voice-latest`) in `GrokVoiceProvider` and add unit tests asserting the list/default and createSession defaulting, verify `.\kotlin.bat test --tests "*GrokVoice*"`
- [ ] 1.3 Update the fake `SpeechToSpeechProvider` to expose a deterministic supported-models list, verify fake/registry tests pass with `.\kotlin.bat test`

## 2. Settings catalog port and DI wiring

- [ ] 2.1 Add `ProviderCatalog` port + option types in `settings/domain` and a `ProviderRegistry`-backed implementation wired in DI/composition with no `settings` → `livetutor` imports, verify `.\kotlin.bat check` and boundary grep shows no cross-feature imports
- [ ] 2.2 Add unit tests for catalog mapping (provider/model options, default in list) and DI module resolution, verify `.\kotlin.bat test` passes

## 3. Strictly selectable Settings UI

- [ ] 3.1 Replace provider/model drafts/actions with `SelectProvider`/`SelectModel`, `availableProviders`/`availableModels` state, provider-switch model reset, and legacy unknown-value fallback in `SettingsViewModel`/`SettingsUiState`/`SettingsAction`, verify `SettingsViewModelTest` covers selection, reset, and fallback
- [ ] 3.2 Replace free-text editors with selectable provider/model controls in `SettingsScreen`, verify the screen renders the selected provider/model options and readiness banner (add/update Compose/UI coverage as applicable)

## 4. Integration verification

- [ ] 4.1 Run `.\kotlin.bat test` and `.\kotlin.bat check`, verify full suite and check pass; run `openspec validate --change selectable-provider-model`, verify no validation errors
