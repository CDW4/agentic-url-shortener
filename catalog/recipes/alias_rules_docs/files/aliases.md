# Custom endings (aliases)

When you create a link you can choose its ending, for example `go.example/launch-2026`.
Send it as `customAlias` in `POST /api/v1/links`. Leave it out to get a random code.

## Rules

| Rule | Allowed | Refused |
|---|---|---|
| Length is 3 to 32 characters | `abc`, `launch-2026` | `ab` |
| Letters, digits, `-` and `_` only | `promo_2026` | `has space`, `a/b` |
| Starts with a letter or digit | `2026-sale` | `-sale`, `_sale` |
| Not a reserved word, in any letter case | `apis` | `api`, `API`, `Docs` |

Reserved words: `api`, `actuator`, `v3`, `swagger-ui`, `docs`, `health`, `admin`, `static`, `error`.
They are paths the service itself uses.

## What you get back

| Situation | Response |
|---|---|
| The alias breaks a rule above | `422 Unprocessable Entity`, with the reason |
| Someone already uses the alias | `409 Conflict`, "Alias unavailable" |
| All good | `201 Created`, with the short link |

Every rule on this page is checked by `AliasRulesTest`.
