---
label: Getting started
icon: rocket
order: 1000
expanded: true
---

# Getting started

The way from nothing to your first logged day, in order:

1. [Install the server](docker-server.md) in Docker, or take the [desktop app](desktop-app.md), which runs the same server on
   the computer you sit at.
2. [First start](first-start.md): make the administrator account and look around the workspace.
3. Upload a food database (administrators): [Food databases](../administration/food-databases.md). Without one you can still
   make your own [custom foods](../foods/custom-foods.md).
4. Tell nomd about your body in [Settings](../settings.md): age, sex, height, weight and the daily calorie limit that the diary's
   budget is made from.
5. Log your first meal in [The diary](../diary/index.md).

Then, when you want them: a [language model](../language-models.md) for the evaluation, the chat and logging from photos, and the
[phone app](../phone/index.md).

## What you need

| You need | For |
|---|---|
| Docker with Docker Compose, **or** the desktop app | running the server |
| About 1 GB of memory for the server | the Docker setup gives Java 512 MB of heap |
| A web browser | using nomd on a computer |
| A food database file (optional, but you will want one) | generic and branded foods: USDA, Open Food Facts and national tables. The administrator downloads the file from the database's site and uploads it |
| A language model (optional) | the evaluation of the day, the diary chat, logging from words and photos. Any OpenAI compatible server, or a hosted one; a model that takes images is needed for photos |
| Java 25 and Maven 3.9 (only to build from source) | building the desktop app or the server yourself |

The Docker image and the desktop app contain the server and its web pages, but no food data. Foods are uploaded by the
administrator after the first start.

## Which one: Docker or the desktop app?

| | Docker server | Desktop app |
|---|---|---|
| For | a machine that stays on: a home server, a rented server, a Raspberry Pi class computer | one computer, for one person |
| Reach it from | any computer and the phone app on your network, or from outside behind HTTPS | that computer only (it listens on `127.0.0.1`) |
| Data in | `data/` next to the checkout | `.nomd` in your home folder |
| Updates | `rebuild.sh`, or Admin → Update | install the new version over the old one |

The phone app needs a server it can reach, so use Docker (with HTTPS) if you want the phone app away from home.
