// Tests firestore.rules against Firebase's local emulators, over their REST API, so nothing has to be installed:
//   npx firebase-tools@14 emulators:exec --only firestore --project demo-medicrx "node tools/rules_test.mjs"
// It empties the emulator's database first. CI runs it before the shared suite.
import { createHash } from 'node:crypto';

const HOST = 'http://127.0.0.1:8080';
const ROOT = 'projects/demo-rules/databases/(default)/documents';
const G = '062600388926';
let failed = 0;

const b64 = (o) => Buffer.from(JSON.stringify(o)).toString('base64url');
/** The emulator takes unsigned tokens. */
const token = (uid) => `${b64({ alg: 'none' })}.${b64({ sub: uid, user_id: uid, aud: 'demo-rules', iss: 'https://securetoken.google.com/demo-rules', iat: 1, exp: 9999999999 })}.`;
const as = (uid) => (uid ? { Authorization: `Bearer ${uid === 'owner' ? 'owner' : token(uid)}` } : {});
const value = (v) => typeof v === 'number' ? { integerValue: String(v) } : v instanceof Uint8Array ? { bytesValue: Buffer.from(v).toString('base64') }
  : typeof v === 'object' ? { mapValue: { fields: fields(v) } } : { stringValue: v };
const fields = (o) => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, value(v)]));
const set = (path, o) => ({ update: { name: `${ROOT}/${path}`, fields: fields(o) } });
const mark = (uid, gtin = G) => createHash('sha256').update(`${uid}|${gtin}`).digest('hex');

async function write(uid, ...writes) {
  const r = await fetch(`${HOST}/v1/${ROOT}:commit`, { method: 'POST', headers: { ...as(uid), 'Content-Type': 'application/json' }, body: JSON.stringify({ writes }) });
  return r.status;
}
const get = async (uid, path) => (await fetch(`${HOST}/v1/${ROOT}/${path}`, { headers: as(uid) })).status;

function check(what, got, want) {
  if (got !== want) failed++;
  console.log(`${got === want ? 'ok' : 'FAILED'}: ${what}${got === want ? '' : ` (${got}, not ${want})`}`);
}
const YES = 200, NO = 403;

await fetch(`${HOST}/emulator/v1/${ROOT}`, { method: 'DELETE' });
const P = `products/${G}`;
const facts = { name: 'Pepcid AC', parts: '[{"name":"Famotidine","strength":"20 mg"}]', size: '80 tablets', din: '02273357' };
const first = { ...facts, n: 1, s: {} };
const by = (uid, at = P) => set(`${at}/by/${mark(uid)}`, {});

check('adding needs signing in', await write(null, set(P, first)), NO);
check('adding needs a mark', await write('ann', set(P, first)), NO);
check("not with someone else's mark", await write('ann', set(P, first), by('bob')), NO);
check('no other fields', await write('ann', set(P, { ...first, expiry: '2028-09-30' }), by('ann')), NO);
check('not as if many checked it', await write('ann', set(P, { ...first, n: 5 }), by('ann')), NO);
check('a DIN is 8 digits', await write('ann', set(P, { ...first, din: 'RX123' }), by('ann')), NO);
check('a mark says nothing', await write('ann', set(P, first), set(`${P}/by/${mark('ann')}`, { who: 'ann' })), NO);
check('Ann adds it', await write('ann', set(P, first), by('ann')), YES);
check('anyone can ask about it', await get(null, P), YES);
check('nobody can list the products', await get('ann', 'products'), NO);
check('nobody can list the marks', await get('ann', `${P}/by`), NO);
check("nor look at someone else's", await get('bob', `${P}/by/${mark('ann')}`), NO);
check('Ann counts once', await write('ann', set(P, { ...first, n: 2 }), by('ann')), NO);
check('Bob counts too', await write('bob', set(P, { ...first, n: 2 }), by('bob')), YES);
check('checking changes nothing', await write('cat', set(P, { ...first, n: 3, name: 'Other' }), by('cat')), NO);
check('nothing is deleted', await write('ann', { delete: `${ROOT}/${P}` }), NO);

const now = { ...first, n: 2 };
const idea = (f, v, n) => set(`${P}/ideas/i1`, { f, v, n });
const inI = `${P}/ideas/i1`;
const named = (n) => ({ ...now, name: 'New name', s: { name: n }, idea: 'i1' });
check('one person changes nothing', await write('ann', set(P, named(1)), idea('name', 'New name', 1), by('ann', inI)), NO);
check('Ann suggests a name', await write('ann', idea('name', 'New name', 1), by('ann', inI)), YES);
check('not twice', await write('ann', idea('name', 'New name', 2), by('ann', inI)), NO);
check('an idea keeps its value', await write('bob', idea('name', 'Rude name', 2), by('bob', inI)), NO);
check('the list takes only what was suggested', await write('bob', set(P, { ...named(2), name: 'Rude' }), idea('name', 'New name', 2), by('bob', inI)), NO);
check('and nothing besides', await write('bob', set(P, { ...named(2), din: '11111111' }), idea('name', 'New name', 2), by('bob', inI)), NO);
check('the list takes it with a second person', await write('bob', set(P, named(2)), idea('name', 'New name', 2), by('bob', inI)), YES);
const back = (n) => set(`${P}/ideas/i2`, { f: 'name', v: 'Pepcid AC', n });
const in2 = `${P}/ideas/i2`;
await write('cat', back(1), by('cat', in2));
check('two against two leaves it', await write('dan', set(P, { ...named(2), name: 'Pepcid AC', idea: 'i2' }), back(2), by('dan', in2)), NO);
await write('dan', back(2), by('dan', in2));
check('three against two changes it back', await write('eve', set(P, { ...now, s: { name: 3 }, idea: 'i2' }), back(3), by('eve', in2)), YES);
check('a small picture', await write('ann', set(`${P}/ideas/i3`, { f: 'pic', v: new Uint8Array(60000), n: 1 }), by('ann', `${P}/ideas/i3`)), YES);
check('not a big one', await write('ann', set(`${P}/ideas/i4`, { f: 'pic', v: new Uint8Array(90000), n: 1 }), by('ann', `${P}/ideas/i4`)), NO);
check('no idea about other things', await write('ann', set(`${P}/ideas/i5`, { f: 'n', v: '9', n: 1 }), by('ann', `${P}/ideas/i5`)), NO);
check('no idea for a product that is not there', await write('ann', set('products/12345670/ideas/i1', { f: 'name', v: 'Aa', n: 1 }), set(`products/12345670/ideas/i1/by/${mark('ann', '12345670')}`, {})), NO);
check('an idea can be asked for', await get(null, inI), YES);
check('ideas are listed a few at a time', await get(null, `${P}/ideas?pageSize=30`), YES);
check('not all at once', await get(null, `${P}/ideas?pageSize=300`), NO);
check('your own backup', await write('ann', set('users/ann/packages/a', { j: '{}' })), YES);
check("nobody else's", await get('bob', 'users/ann/packages/a'), NO);
if (failed) { console.log(`${failed} failed`); process.exit(1); }
console.log('All rules hold');
