// Step 02-dataset -> 03-model: one language model, "Local model", pointing at the fake server (llm/mock-llm.mjs) and marked multimodal,
// so the diary assistant, the evaluation, the photo dialogs and the recipe assistant all use it (the only model is the default one).
// Order matters: General Settings first, then Per Type Settings, then OK (the dialog forgets the key otherwise).
import {dialog, dialogBox, field, fill, idle, llmUrl, login, main, openTab, pick, press, sleep, snap, snapDialog} from '../lib/shot.mjs';

await main(async ({ page }) => {
  await login(page);
  await openTab(page, 'Inference Providers');
  await press(page, 'Add Inference Provider');
  const d = dialog(page);
  await fill(d, 'Name', 'Local model');
  await fill(d, 'Max Context Size', '32768');
  await field(d, 'Multimodal (accepts images)').check();
  await d.getByText('Per Type Settings', { exact: true }).click();
  await idle(page, 400);
  await fill(d, 'OpenAI URL (ends with /v1)', llmUrl);
  await fill(d, 'Api Key', 'demo-key');
  await press(d, 'Refresh');
  await sleep(800);
  await pick(d, 'Model', 'nomd-demo-vision');
  await idle(page, 400);
  await snapDialog(page, 'models-dialog');
  await press(d, 'OK');
  await idle(page, 800);
  await snap(page, 'models-list');
});
