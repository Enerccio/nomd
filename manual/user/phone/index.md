---
label: The phone app
icon: device-mobile
order: 690
expanded: true
---

# The phone app

Logging happens where you eat, so nomd has these ways to be used from a phone.

| | What it is | Good for |
|---|---|---|
| **[The iPhone app](ios.md)** | a native app, iOS 17 or newer | everything you do day to day: the diary, the barcode scanner, photos of meals and labels, foods and recipes, the weighing calculator, statistics. It also keeps your measurements, sleep and workouts in step with [Apple Health](apple-health.md) |
| **[The Android app](android.md)** | a native app, Android 11 or newer, for phones and tablets | the same as the iPhone app, with [Health Connect](android.md#health-connect) in place of Apple Health and two panes on a tablet held sideways |
| **The web workspace on a phone** | the same web page, with a layout for a narrow screen | the diary and the settings, from any phone or tablet with a browser, with nothing installed |

All of them talk to **your server** and nothing else, so the phone has to be able to reach it: on the same network (the address of the computer, like
`http://192.168.1.5:8080`), through a VPN, or at a public address (best with `https`). What an app on the phone cannot do is set up and run the server: that stays in the web, see
[Administration](../administration/index.md).

## The web workspace on a phone

nomd looks at the width of the browser window when you log in. Narrower than 768 pixels (a phone held upright) gets the layout for phones: the menu is a drawer that opens
with the button at the top left, and the part you pick fills the whole screen. Wider gets the desktop workspace. The choice is made at log-in:
rotate the phone, or open a wide window, and **log in again** to change it.

The drawer has only five parts:

- **Diary**: the [diary](../diary/index.md), the same as on the desktop.
- **Settings**: your [settings](../settings.md), with the buttons under the title instead of beside it.
- **Inference Providers**: your [language models](../language-models.md), as a list that fits the screen.
- **Resources**: all the files nomd keeps for you (the pictures you uploaded), with download, replace and delete.
- **Trash**: [restoring what you deleted](../trash.md).

Under the parts are the language, **Change password** and **Logout**.

![The web workspace on a phone with the drawer open](../../images/phone-web-drawer.png)

The foods, recipes, supplements, kitchenware, dashboard, statistics and administration are not in this layout. Use the iPhone or Android app for them, or log in with a window at least as wide as
a tablet held upright.

![The diary in the web workspace on a phone](../../images/phone-web-diary.png)
