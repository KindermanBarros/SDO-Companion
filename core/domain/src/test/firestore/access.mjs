import { test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { doc, getDocFromServer, setDoc, updateDoc } from 'firebase/firestore';

const projectId = 'demo-sdo-regression';
if (process.env.FIRESTORE_EMULATOR_HOST !== '127.0.0.1:8080') {
  throw new Error('Only the isolated local Firestore emulator is supported');
}

test('sheet visibility follows current ownership and campaign access', async (t) => {
  const env = await initializeTestEnvironment({ projectId, firestore: { host: '127.0.0.1', port: 8080 } });
  t.after(() => env.cleanup());
  await env.clearFirestore();
  const sheet = 'characters/hero';
  const campaign = 'campaigns/group';
  const spoiler = 'deityGmCatalog/secret';
  const seed = (path, data) => env.withSecurityRulesDisabled(ctx => setDoc(doc(ctx.firestore(), path), data));
  await seed(campaign, { state: 'ACTIVE', ownerId: 'historian' });
  await seed(sheet, { ownerId: 'owner', campaignId: 'group' });
  await seed(spoiler, { content: 'hidden' });
  const db = uid => env.authenticatedContext(uid).firestore();
  const read = (client, path = sheet) => getDocFromServer(doc(client, path));
  const owner = db('owner');
  const historian = db('historian');
  const stranger = db('stranger');
  await assertFails(read(env.unauthenticatedContext().firestore()));
  await assertSucceeds(read(owner));
  await assertSucceeds(read(historian));
  await assertFails(read(stranger));
  await assertFails(read(owner, spoiler));
  await assertFails(updateDoc(doc(stranger, sheet), { ownerId: 'stranger' }));
  await seed(campaign, { state: 'ACTIVE', ownerId: 'successor' });
  await assertFails(read(historian));
  await assertSucceeds(read(db('successor')));
  await seed(sheet, { ownerId: 'recipient', campaignId: '' });
  await assertFails(read(owner));
  await assertSucceeds(read(db('recipient')));
});
