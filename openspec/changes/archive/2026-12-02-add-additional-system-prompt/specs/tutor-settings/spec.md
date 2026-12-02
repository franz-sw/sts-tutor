# Spec Delta

## ADDED Requirements

### Requirement: Optional additional system prompt setting
Settings SHALL provide a multiline **Additional System Prompt** field with **Save**, **Reset to default**, and **Clear** actions. The setting SHALL use a built-in English default when no value has been saved. Saved values, including an explicit empty value, SHALL survive app restarts. A blank prompt SHALL be valid and SHALL NOT affect session readiness.

#### Scenario: No saved prompt uses the English default
- **WHEN** the user opens Settings with no saved value for this setting, including after upgrading from a version without it
- **THEN** the field shows the built-in default: “If the user opens with a specific topic, address it immediately without an introduction or opening remarks.”

#### Scenario: Saved custom text survives a restart
- **WHEN** the user saves custom multiline text and restarts the app
- **THEN** Settings shows the saved text with its line breaks preserved

#### Scenario: Clearing or saving a blank prompt keeps it empty
- **WHEN** the user selects **Clear** or saves empty or whitespace-only text, then restarts the app
- **THEN** Settings shows an empty field, does not restore the default, and does not change session readiness on account of the empty field

#### Scenario: Reset restores the English default
- **WHEN** the user selects **Reset to default** after saving custom text or clearing the prompt
- **THEN** Settings immediately shows the built-in English text and still shows it after a restart
