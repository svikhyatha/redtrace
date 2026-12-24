# Set B: controlled injected faults

Target repo: https://github.com/svikhyatha/redtrace-setb (toy Maven project, own code only).

- `manifest.csv`: 30 cases. `split` (dev or heldout) is fixed by D-048 and must not change.
  `cause_id` is the injected fault, `gold_phrase` is its root-cause line.
- `faults/<cause_id>/`: files copied over `main` of redtrace-setb to create that fault.
- `inject.ps1 -Repo <clone of redtrace-setb>`: creates one branch `case/<case_id>` per manifest row and pushes it.
- `collect.ps1 -Data <data folder>\setb`: after the Actions runs finish and the job logs are downloaded by hand
  (run page, Download log archive), copies them to the data folder (outside git) and checks
  that each gold phrase occurs in 1 to 5 lines. It prints no log text.
- Logs are not committed. Held-out logs are not read or scored until the rules are frozen.
