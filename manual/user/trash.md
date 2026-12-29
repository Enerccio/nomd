---
label: Trash
icon: trash
order: 720
---

# Trash

Almost nothing in nomd is deleted at once. What you delete (a diary entry, a measurement, an exercise, a supplement stack, a piece of
kitchenware, food of the [inventory](inventory.md), its places and receipts, a model, a food or a recipe) goes to the **Trash** tab, and stays there until an administrator runs the
[cleanup](administration/index.md#cleanup). Until then you can bring it back.

![The Trash tab](../images/trash.png)

The tab lists what you deleted: the **Type** of each object, its **Name** and when it was **Deleted**. An administrator also sees a column
with the **User** and what every user deleted, and can filter by user.

| Control | What it does |
|---|---|
| **Type** | shows one kind of object only (*All types* by default) |
| **Refresh** | reads the list again |
| **Restore Selected** | brings the checked rows back |
| **Delete Permanently** | stays dimmed: nomd removes deleted objects for good only through the administrator's cleanup |

Tick the rows you want back and press **Restore Selected**, after the question *Restore 3 selected objects?*. The tabs of the
workspace show them again at once, a restored diary entry back on its day, a restored stack in **Supplements**.

An object that **belongs to a deleted object** can only be restored with it (the ingredient lines of a deleted recipe, say).
When you select something that needs a deleted object you did not select, nothing is restored, and the page says which one it needs:
*Nothing was restored. These objects need a deleted object that is not selected. Select it too, or leave them deleted.* Select that
one too and try again.

## Good to know

- After the administrator's **Cleanup** the objects that no longer have a use are gone for good, with the data that belonged only to
  them, and cannot be restored. Deleted objects that are still used somewhere (a food that a diary entry points at) are kept.
- Photos sent to the [recipe assistant](foods/recipes.md#the-recipe-assistant) go to the trash by themselves after 30 days. One you restore stays for
  another 30 days.
- A supplement stack you un-tick in the diary sends its entries to the trash, and the stack remembers that you skipped it that day, so a stack that
  logs itself does not log again.
- Foods and recipes can be deleted in the [iPhone app](phone/ios.md#foods) or through the API, not in the web. They are restored here.
- The [iPhone app](phone/ios.md) has no trash screen: restore in the web.

On a phone, the web workspace has the same tab under its menu, with a list that fits the screen.
