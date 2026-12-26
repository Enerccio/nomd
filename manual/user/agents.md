---
label: Connect an agent
icon: hubot
order: 735
---
# Connect an agent

An AI agent such as Claude can read your diary and log food for you through nomd's **MCP server** (Model Context Protocol). You ask
it in your own words, for example "log two pears for lunch" or "how did my protein go this week?", and it uses nomd's tools to look
things up and log them. It works as you: it sees only your data.

The address to give the agent is your server's address followed by `/api/v1/mcp`, for example `https://nomd.example.com/api/v1/mcp`.

## With a login (Claude's connectors and other apps)

Apps that support MCP connectors log in by themselves:

1. Add a custom connector in the agent's app with the address above.
2. The app opens nomd in your browser. Log in if you aren't logged in yet.
3. nomd shows **Allow an application**, with the app's name and the address it returns to. Check that the address belongs to the
   app you are connecting, then press **Approve**. **Deny** sends the app away.
4. The browser returns to the app, which is now connected.

The app then appears in [Settings → API keys](settings.md#api-keys-and-pairing-a-device), where **Revoke** disconnects it.

The server has to be reachable from the agent: Claude's connectors call it from the internet, so a server only on your home network
needs an address that is reachable from outside (for example behind a reverse proxy with HTTPS). An administrator must have the device
login turned on ([Administration](administration/index.md#api-access)); it is on by default.

## With a key (agents on your computer)

An agent that runs on your computer, such as Claude Code, can use an [API key](settings.md#api-keys-and-pairing-a-device) instead:
make one with **Read** (it only looks) or **Write** (it also logs), and give the agent the header `Authorization: Bearer <key>`. For
Claude Code:

```bash
claude mcp add --transport http nomd https://nomd.example.com/api/v1/mcp --header "Authorization: Bearer <key>"
```

## What an agent can do

| | Tools |
|---|---|
| Look up | search foods, a food with its nutrients and portions, a barcode, a day, a week or any range of days against your targets, a day's entries with their ids, the calendar, the history of a measurement, the foods that gave the most of a nutrient, your targets, the [inventory](inventory.md) (all of it, what ends soon, a place, a search) with the stored recipes, the [shopping list](inventory.md#shopping-list) with the recipes planned to cook, which of your recipes there is food for, the activities of exercise, the names of nutrients, measurements and meal groups |
| Log (a key with **Write**) | log a food, change or remove an entry, log exercise, record a measurement, tick a supplement stack, add water, finish a day and set its note, add food to the inventory, take it off (thrown away, ran out, eaten without logging) and move it, say that a recipe was [cooked](inventory.md#cooking), put something on the [shopping list](inventory.md#shopping-list), plan a [recipe to cook](inventory.md#recipes-planned-to-cook), save a recipe with its ingredients, steps and the page it came from |

An agent changes the inventory at once: nomd asks nothing, so let the agent's app ask you before it uses a tool that writes. Food that it logs in the
diary comes off the inventory by itself. Ask it, for example, *what should I cook tonight from what I have?* or *find me a recipe for Salisbury steaks, save it and put what I lack on my list*.

An agent **can't create foods**: nomd never takes nutrient values that a language model made up. When a food is missing, add it in
nomd, for example from a photo of its label ([Foods from photos](foods/custom-foods.md#foods-from-photos)), and the agent will find it.
