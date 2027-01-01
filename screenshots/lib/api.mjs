// The HTTP API of the screenshot server (/api/v1) as Alex: the password grant gives a token (the app's own login), so a flow can make the
// data that the data file does not hold (stacks, cookware, the profile) and change data between pictures.
import {baseUrl, users} from './shot.mjs';
import {tr} from './tr.mjs';

let token = null;

export async function login(who = users.admin) {
  const res = await fetch(baseUrl + '/oauth/token', {
    method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'password', username: who.login, password: who.password, client_id: 'screenshots', client_name: 'screenshots' }),
  });
  if (!res.ok) throw new Error('login to the API: ' + res.status + ' ' + await res.text());
  token = (await res.json()).access_token;
}

/** Calls the API: api('GET', '/foods'), api('POST', '/stacks', {...}). Throws with the server's error on a failure. */
export async function api(method, path, body) {
  if (!token) await login();
  const res = await fetch(baseUrl + '/api/v1' + path, {
    method, headers: { Authorization: 'Bearer ' + token, ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${text.slice(0, 300)}`);
  return text ? JSON.parse(text) : null;
}

/** The id of the user's own food with this (English) name. */
export async function foodId(name) {
  const food = (await api('GET', '/foods')).find(f => f.name === tr(name));
  if (!food) throw new Error('no food ' + name);
  return food.id ?? food.uuid;
}
