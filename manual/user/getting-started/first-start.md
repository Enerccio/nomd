---
label: First start
icon: sign-in
order: 980
---

# First start

Open the server's address in a browser: `http://localhost:8080` for the Docker setup on the same machine, `http://127.0.0.1:8765`
for the [desktop app](desktop-app.md). On a new installation the first visit asks for the administrator account, in a window
titled **Login** that cannot be closed until you have filled it in:

| Field | What to enter |
|---|---|
| **Username** | the name you log in with. It cannot contain slashes, colons, quotes, asterisks or the other characters a file name cannot hold, start or end with a dot, or end with `-deleted` |
| **Full Name** | your name as nomd shows it, for example in the diary chat |
| **Password** | your password |
| **Repeat password** | the same again |
| **Administrator** | ticked, and it stays ticked: the first account is the administrator, which is what lets you open the [Administration](../administration/index.md) page later |

Press **OK**. If you leave the password empty nomd warns you and asks again: on a server every account needs a password.

![The first start asks for the administrator](../../images/first-start.png)

After that the login page takes over. Sign in with the account you made. **Save login** keeps you signed in on this browser for
30 days (an administrator can switch that off for the server, see [Server (Docker)](docker-server.md)); leave it off on a
computer that is not yours.

![The login](../../images/login.png)

Other people get their own accounts from the administrator, in **Admin → Users**. Everyone has a separate diary, foods and
settings; only the food databases are shared.

## The workspace

After the login you are in the workspace: a list of tabs on the left and the open tab on the right.

![The workspace after the login](../../images/workspace.png)

| Tab | What it holds |
|---|---|
| **Dashboard** | today at a glance, with buttons that add food, a measurement or exercise. See [Dashboard](../dashboard.md) |
| **Diary** | the food you ate, day by day. See [The diary](../diary/index.md) |
| **Recipes** | your recipes, cooked by weight. See [Recipes](../foods/recipes.md) |
| **Custom foods** | your own foods and supplements. See [Custom foods](../foods/custom-foods.md) |
| **Food database** | a search of the shared databases the administrator uploaded. See [Food database](../foods/food-database.md) |
| **Supplements** | supplement stacks: what you take, when. See [Supplements](../supplements.md) |
| **Kitchenware** | your pots, pans and boxes with their weights. See [Kitchenware](../kitchenware.md) |
| **Statistics** | graphs over time. See [Statistics](../statistics.md) |
| **Settings** | your profile and daily calorie limit, nutrition labels, the diary, nutrient targets, API keys. See [Settings](../settings.md) |
| **Inference Providers** | the language models nomd may use. See [Language models](../language-models.md) |
| **Resources** | the files nomd keeps for you, such as photos of foods and kitchenware, with what uses them |
| **Trash** | what you deleted, until it is removed for good. See [Trash](../trash.md) |

**Recipes**, **Custom foods** and **Food database** share one working area. Picking one in the list shows it alone; the others
wait, and what you were doing in them (a recipe half edited) is kept. While one of them is on screen, the other two have a
**+** (**Open beside**) in the list that opens them next to it, so a recipe and the custom food it is missing can be edited side by
side.

Below the tabs:

- **Admin** (administrators only) opens the [Administration](../administration/index.md) page.
- The **language** of the interface: English, German, French, Spanish, Italian, Czech, Slovak, Japanese or Korean. Next to it a
  button switches between the **light and the dark theme**. Both are kept for your account.
- **Change Password** opens a window with your current password and the new one twice, and a box **Log out everywhere else (other browsers and all saved logins)**
  that ends your other sessions and saved logins.
- **Logout**.

A number field also takes a calculation: type *144/30* or *3\*60* (also with **+**, **−**, parentheses and a decimal comma)
and it becomes the result when you leave the field. Something that is neither a number nor a calculation marks the field red.

Most tabs save what you do as you do it. **Settings** has a **Save** button and a **Discard Changes** button: with changes you
did not save, nomd tells you to save or discard them before you can leave the tab.

### Back and Forward

The browser's **Back** and **Forward** move between the places you were at: the tabs, the diary's days, the foods and recipes you
opened, the tabs inside Settings, Statistics and Admin. Each place has its own address, so you can reload the page, bookmark it or
open it in another browser tab.

- With a window open, **Back** closes it. **Forward** does not open it again. A window that has to be answered (a question, a form
  that Esc does not close) stays.
- With a food or recipe you changed and did not save, **Back** asks first, as the arrow back does. Unsaved settings keep you on
  their page.

### On a phone or a narrow window

When the browser window is narrower than 768 pixels, nomd shows a phone layout instead: a button in the top bar opens a drawer with
**Diary**, **Settings**, **Inference Providers**, **Resources** and **Trash**, and the open one fills the screen. The diary is the
same as on the desktop. For everyday logging on a phone the [phone app](../phone/index.md) is better.

## Next

1. If you are the administrator, upload a food database: [Food databases](../administration/food-databases.md). It is the first
   thing to do on a new server, or searching for foods finds nothing.
2. Fill in your body and your calorie limit in [Settings](../settings.md).
3. Log a first meal in [The diary](../diary/index.md).
