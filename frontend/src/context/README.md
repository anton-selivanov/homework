# Context

React context providers for app-wide shared state. Each provider is split
across two files so the component-only export satisfies
`react-refresh/only-export-components`:

- `<Name>Context.tsx` — the context object + the `use<Name>()` hook, which
  throws a helpful error when used outside its provider.
- `<Name>Provider.tsx` — the stateful provider component that owns the value.

## Providers

| Provider               | Files                                                  | Shared state                                                                    | Mounted where                        |
| ---------------------- | ------------------------------------------------------ | ------------------------------------------------------------------------------- | ------------------------------------ |
| `ToastProvider`        | `ToastContext.tsx` + `ToastProvider.tsx`               | App-wide toast notifications (`useToast().toast(...)`; the top-center viewport) | `App.tsx` (root, outermost)          |
| `UserProvider`         | `UserContext.tsx` + `UserProvider.tsx`                 | Current user + role, login/logout                                               | `App.tsx` (root)                     |
| `SettingsProvider`     | `SettingsContext.tsx` + `SettingsProvider.tsx`         | The user's personal settings + parent/kid flag                                  | `AppShell.tsx` (authenticated shell) |
| `MediaContentProvider` | `MediaContentContext.tsx` + `MediaContentProvider.tsx` | The editor's markdown text (single source of truth shared with the media layer) | per-form, inside `PostEditorForm`    |

## Conventions

- Consume via the `use<Name>()` hook — never `useContext` directly.
- Keep each context value small and focused; if a provider starts holding
  several unrelated slices, split it into one provider per concern.
- Provider scope matches its lifetime: app-wide state at the root, per-feature
  state (like the editor's content) as deep as the feature needs it.
