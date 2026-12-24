# Set C: new held-out faults for analyzer A2

Same toy repo as Set B: https://github.com/svikhyatha/redtrace-setb (own code only). See D-063.

- `manifest.csv`: 10 cases (k31 to k40), 10 different faults, all held out. Fixed before any A2 rule exists.
- `faults/<cause_id>/`: files copied over `main` of redtrace-setb to create that fault.
- Push the cases: `..\set-b\inject.ps1 -Set <this folder> -Repo <clone of redtrace-setb>`.
- Collect the logs: `..\set-b\collect.ps1 -Set <this folder> -Data <data folder>\setc`.
- Logs are not committed, and not read or scored until the A2 rules are frozen.
