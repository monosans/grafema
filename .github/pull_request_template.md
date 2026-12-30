<!--
Pull requests are squash-merged, so write the title in the Conventional Commits
style: `fix: ...`, `feat: ...`, `docs: ...`, `refactor: ...`, `test: ...`, `chore: ...`.

CI runs the linters and tests. To catch failures before you push, run:

./gradlew ktlintFormat :app:lintGithubDebug :app:testGithubDebugUnitTest
uvx prek run --all-files

CodeRabbit reviews the pull request a few minutes after you open it. Fix or
answer each of its findings: AGENTS.md says how.
-->

## Summary

<!-- What does this change, and why? -->

## Related issues

<!-- `Closes #123` closes the issue on merge. Remove this section if there are none. -->

## Testing

<!-- How did you check that this works? For a change to the interface, add screenshots. -->

## Checklist

- [ ] New behavior has tests.
- [ ] New text is in `values/strings.xml` and in every `values-*/strings.xml`.
- [ ] `CHANGELOG.md` describes any user-visible change under `[Unreleased]`.
- [ ] `README.md` and `README.ru.md` match the change.
- [ ] My changes come under the license of the project and may also be released under other terms.
