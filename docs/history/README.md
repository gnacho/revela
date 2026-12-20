# History

Finished planning material from the first months of the project, kept because
deleting it would read as tidying something away, and `git log` keeps it anyway.
None of it describes how the app works today. For that, read the
[README](../../README.md) and the code.

## What is here

- `plan/` - the MVP plan, its phases and its todo list, written between October
  and December 2026. The todo still has unticked lines for work that has since
  been done; it was abandoned in favour of the issue tracker, which is where
  anything live now lives.
- `plan/rea-analysis.md` and `plan/rea-snapseed-resources.md` - notes from
  looking at Snapseed to work out what to build.
- `gates-phase-5.md` - the acceptance gates of phase 5, all of them met. Its
  `CHECK:` lines are commands against absolute paths on the laptop they were
  written on, and against Gradle tasks that no longer exist since the build
  gained flavours. They cannot be run and are not meant to be.

## About the Snapseed notes

They are what they say they are: Snapseed was installed on an emulator and its
APK was inspected, mostly with `aapt2`, to settle questions a screenshot cannot
answer, such as how many tools there are and how many blend modes Double
Exposure offers. The notes record that the release is obfuscated with ProGuard
and that reading the code "da poco", which is also why none of it could have
been copied even by accident.

What came out of that was a feature list and a vocabulary. The tool names in
this app are Snapseed's, deliberately, so that someone who already knows
Snapseed can find their way around; see
[#93](https://github.com/gnacho/revela/issues/93) for that decision and its
reasoning. What did not come out of it is code, resources, icons or layouts:
every pixel and every line here was written for this app.
