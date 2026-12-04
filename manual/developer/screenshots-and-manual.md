---
label: Screenshots and the manual
icon: image
order: 670
covers:
  - screenshots/SCREENSHOTS.md
  - retype.yml
  - tools/retype_build.sh
  - tools/check_dev_docs.py
  - .github/workflows/manual.yml
verified: d234179
---

# Screenshots and the manual

## The manual

The manual is [Retype](https://retype.com): `retype.yml`, sources in `manual/` (`user/` and `developer/`), pictures in
`manual/images/`. `tools/retype_build.sh` builds it into `docs/` (not in Git) with the version of `nomd-parent` from the root
POM. The `Manual` workflow (`.github/workflows/manual.yml`) builds it on `master` and publishes it to GitHub Pages. It is
English only for now.

```bash
tools/retype_build.sh          # build into docs/
npx retype start               # serve it with live reload while writing
```

The pages of this guide carry `covers` (the files they describe) and `verified` (the commit they were checked against).
`python3 tools/check_dev_docs.py` lists the pages whose files changed since; `--stamp` marks pages as verified at `HEAD`, in a
commit of their own after the review. A page is only as good as its `covers`.

When you build a feature or fix a bug, update what describes it: the user guide in `manual/user`, this guide, and the flows of
the pictures (`screenshots/flows`) when a screen changed.

## The pictures

`screenshots/` is a scripted environment that takes every picture of the manual from the same made-up dataset, modelled on
Joi's and Marginalia's. Its full description, with the table of every picture, the flow that takes it and the pages that use
it, is `screenshots/SCREENSHOTS.md`. In short:

- its own server on port 8189 with its own data folder (`screenshots/.data/nomd`), never `~/.nomd`;
- a fake inference server on port 8188 that answers by rules (`llm/rules.mjs`) and plays nomd's tool loops, so there is no
  model, key or network;
- the dataset is the account *Alex Novak* (`alex` / `nomd-demo`) with 60 days of a made-up diary, written by
  `dataset/alex.mjs` as a nomd data file and imported through the UI; the photos are drawn by `dataset/pictures.mjs`;
- headless Google Chrome driven by Playwright (1920x932, light theme);
- step snapshots of the data folder, so a picture is taken from a named state.

```bash
cd screenshots && npm install                    # once
bin/rebuild.sh                                   # the whole setup chain from an empty data folder
bin/shoot-all.sh                                 # all pictures that the chain does not take itself
bin/publish.sh --dry ; bin/publish.sh            # compare / copy out/*.png to manual/images/
bin/shoot-some.sh 06-users shoot-foods.mjs       # restore a state and run only those flows
```

The chain (`bin/chain.txt`) lists each step: a flow and the snapshot taken after it (`01-admin` to `06-users`). The flows
that only look (`shoot-diary`, `shoot-foods`, `shoot-settings`, `shoot-phone`) run on `06-users`; `shoot-llm`, which keeps an
evaluation and creates foods, runs on a fresh copy of it. The iPhone app's pictures are taken by hand in the iOS Simulator
against the same server; `SCREENSHOTS.md` has the steps.

Rules: one state per picture; never use real data; after a flow fails, restore the step; a control's text beats a
coordinate; look at the pictures with your own eyes before publishing.
