# The printed guide to the iPhone app

A PDF to print (A4) for the people who use the app: `out/nomd-iphone-guide-en.pdf` and `out/nomd-iphone-guide-sk.pdf`, each with pictures
of the app in its own language, of the made-up user Alex. It covers only the iPhone app; the online manual (`manual/`) is the full description.

| File | What it is |
|---|---|
| `en.mjs`, `sk.mjs` | the text and which pictures stand beside it, page by page; both have the same pages |
| `build.mjs` | makes the PDF. `{{Add food}}` in a text is the app's own English text, replaced from its String Catalog, so the guide says what the phone shows. It fails on a text the app does not have, a missing picture and a page that runs over |
| `../flows/06-language.sh`, `../flows/07-guide.mjs` | the data that only the guide needs: the language, blood tests, sharing, a receipt, plans |
| `../ios/GuideShots.swift` | the UI test that opens each screen and photographs it |

## Making it

```sh
export SHOT_LANG=en            # or sk; each has its own data (.data, .data-sk)
bin/guide.sh                   # the data, then the server on 8189 with the fake model
bin/ios-shots.sh <udid>        # the pictures, into out/guide-<lang>/ (about 20 minutes)
node guide/build.mjs en        # the PDF
```

- The app must be built for the Simulator first (`CLAUDE.md`, *Commands*). Use a simulator of its own: its language, region and status bar are changed.
- `bin/ios-shots.sh <udid> diary,foods` takes only these pictures again; `SHOT_TESTS="test4Inventory"` one part.
- *Today* is a part of the data: take the pictures on the day `bin/guide.sh` ran, or run it again. `TZ` set for all of them moves the day's end.
  The app takes only an offset (the Simulator does not know zone names): it follows `TZ`, or `SHOT_APP_TZ=GMT-1200`.
- For Slovak, `SHOT_NAMES` is a folder with the Slovak names of the food databases (`<database>.tsv` with `source_id name name_sk`) and
  `activity-names.json`, taken from a server that has translated them. They are not in Git. Without it the databases stay English.
- `bin/stop-app.sh` and `bin/stop-llm.sh` at the end, and shut the simulator down.
