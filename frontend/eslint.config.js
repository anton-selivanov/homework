import js from '@eslint/js';
import globals from 'globals';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import tseslint from 'typescript-eslint';
import { defineConfig, globalIgnores } from 'eslint/config';
import prettier from 'eslint-config-prettier';

export default defineConfig([
  globalIgnores(['dist', '.vite']),
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      js.configs.recommended,
      tseslint.configs.recommended,
      reactHooks.configs['recommended-latest'],
      reactRefresh.configs.vite,
      // Prettier owns formatting (single quotes, 100-col, trailing commas — see
      // .prettierrc.json). It must come last so it turns off rules that would
      // fight the formatter; it does not touch our custom no-restricted-* rules.
      prettier,
    ],
    languageOptions: {
      ecmaVersion: 2020,
      globals: globals.browser,
    },
    rules: {
      // Allow the "destructure to omit" idiom (e.g. `node: _node, ...rest`), which
      // react-markdown component overrides need to strip the `node` prop before
      // spreading the rest onto a DOM element.
      '@typescript-eslint/no-unused-vars': ['error', { ignoreRestSiblings: true }],
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              // Match ANY per-domain type file (e.g. types/post) so a *new*
              // domain file is caught automatically — no need to extend this list.
              // The barrel itself (../types) has no trailing segment and stays allowed.
              group: ['**/types/*'],
              message: 'Import from the types barrel (`../types`) instead of a per-domain file.',
            },
          ],
        },
      ],
      // Enforce "route all HTTP through api/": only api/http.ts may call fetch().
      'no-restricted-globals': [
        'error',
        {
          name: 'fetch',
          message:
            'Route all HTTP through src/api/<domain>.ts (which uses api/http.ts); no inline fetch in components or hooks.',
        },
      ],
      // Enforce the "no toISOString for API datetimes" rule (use utils/timezone.ts).
      'no-restricted-syntax': [
        'error',
        {
          selector: 'MemberExpression[property.name="toISOString"]',
          message:
            'Do not use Date.toISOString() for API datetimes. Use localToIso / localDateStr from utils/timezone.ts.',
        },
      ],
    },
  },
  // api/ is the one place allowed to call the global fetch().
  {
    files: ['src/api/**/*.ts'],
    rules: {
      'no-restricted-globals': 'off',
    },
  },
  // ── Layer boundaries (enforced, not prose) ─────────────────────────────────
  // `no-restricted-imports` is a single rule, so every boundary block below
  // re-includes the types-barrel pattern it also wants to keep. (Test files
  // get their exemption in the last block — later entries win the cascade.)
  {
    // pages/ are thin views: data work (fetches, API calls) belongs in a
    // controller hook under hooks/ — never imported straight from api/ or services/.
    files: ['src/pages/**/*.ts', 'src/pages/**/*.tsx'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/types/*'],
              message: 'Import from the types barrel (`../types`) instead of a per-domain file.',
            },
            {
              group: ['**/api/**', '**/services/**'],
              message:
                'Pages must not import api/ or services/ directly — delegate to a controller hook in hooks/ (see pages/README.md).',
            },
          ],
        },
      ],
    },
  },
  {
    // components/ are presentational: state and logic live in hooks/ (or the
    // owning page), data flows in as props.
    files: ['src/components/**/*.ts', 'src/components/**/*.tsx'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/types/*'],
              message: 'Import from the types barrel (`../types`) instead of a per-domain file.',
            },
            {
              group: ['**/api/**', '**/services/**'],
              message:
                'Components must not import api/ or services/ directly — state and logic belong in hooks/; data flows in as props.',
            },
          ],
        },
      ],
    },
  },
  {
    // utils/ and domain/ are React-free foundations: no hooks, no api, no services.
    files: ['src/utils/**/*.ts', 'src/domain/**/*.ts'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/types/*'],
              message: 'Import from the types barrel (`../types`) instead of a per-domain file.',
            },
            {
              group: ['**/hooks/**', '**/api/**', '**/services/**'],
              message:
                'utils/ and domain/ must stay React-free: no hooks/api/services imports (see utils/README.md).',
            },
          ],
        },
      ],
    },
  },
  {
    // Test files mock the api/ layer to isolate a unit — exempt from the
    // boundary bans above (this block is last, so it wins the cascade), but
    // the types-barrel rule still applies.
    files: ['**/*.test.ts', '**/*.test.tsx'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            {
              group: ['**/types/*'],
              message: 'Import from the types barrel (`../types`) instead of a per-domain file.',
            },
          ],
        },
      ],
    },
  },
]);
