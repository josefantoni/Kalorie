#!/usr/bin/env node
const { execFileSync } = require('node:child_process');
const fs = require('node:fs');
const path = require('node:path');
const { fail, readNotes, storeNotes } = require('./store-notes');

const serviceAccount = 'play-publisher@kalorie-bf11c.iam.gserviceaccount.com';
const host = 'https://androidpublisher.googleapis.com';
const app = 'androidpublisher/v3/applications/antoni.kalorie';
const bundle = path.resolve(__dirname, '../../../../Android/app/build/outputs/bundle/release/app-release.aab');

function accessToken() {
  return execFileSync('gcloud', [
    'auth', 'print-access-token',
    `--impersonate-service-account=${serviceAccount}`,
    '--scopes=https://www.googleapis.com/auth/androidpublisher',
  ], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
}

async function request(token, method, url, body, contentType = 'application/json') {
  const response = await fetch(`${host}/${url}`, {
    method,
    headers: { Authorization: `Bearer ${token}`, ...(body && { 'Content-Type': contentType }) },
    body,
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`${method} ${url}: ${response.status} ${text}`);
  return text ? JSON.parse(text) : {};
}

async function uploadDraft(token, edit, track, notes, version) {
  if (track.releases?.some((release) => release.status === 'draft')) {
    throw new Error('the production track already has a draft release, delete it in Play Console first');
  }
  const { versionCode } = await request(
    token, 'POST', `upload/${app}/edits/${edit}/bundles?uploadType=media`,
    fs.readFileSync(bundle), 'application/octet-stream',
  );
  const draft = {
    name: `${version} (${versionCode})`,
    status: 'draft',
    versionCodes: [String(versionCode)],
    releaseNotes: notes.map(({ language, text }) => ({ language: language.playTag, text })),
  };
  await request(token, 'PUT', `${app}/edits/${edit}/tracks/production`, JSON.stringify({
    track: 'production',
    releases: [draft, ...(track.releases ?? [])],
  }));
  await request(token, 'POST', `${app}/edits/${edit}:commit`);
  console.log(`draft release ${draft.name} is in Play Console`);
}

async function submitDraft(token, edit, track, versionCode) {
  const draft = track.releases?.find((release) => release.status === 'draft' && release.versionCodes?.includes(versionCode));
  if (!draft) throw new Error(`no draft release with versionCode ${versionCode} on the production track`);
  await request(token, 'PUT', `${app}/edits/${edit}/tracks/production`, JSON.stringify({
    track: 'production',
    releases: [{ ...draft, status: 'completed' }],
  }));
  await request(token, 'POST', `${app}/edits/${edit}:commit`);
  console.log(`${draft.name} is sent for review`);
}

async function main() {
  const [input, versionCode, managed] = process.argv.slice(2);
  const isCheck = input === '--check';
  const isSubmit = input === '--submit';
  if (!input || (isSubmit && (!/^\d+$/.test(versionCode ?? '') || managed !== '--managed-publishing-is-on'))) {
    fail('usage: play-upload.js <notes.json | --check | --submit <versionCode> --managed-publishing-is-on>');
  }
  const data = isCheck || isSubmit ? null : readNotes(input);
  const notes = data && storeNotes(data, 'play');

  const token = accessToken();
  const { id: edit } = await request(token, 'POST', `${app}/edits`);
  try {
    const track = await request(token, 'GET', `${app}/edits/${edit}/tracks/production`);
    if (isCheck) {
      console.log(JSON.stringify(track.releases?.map(({ name, status, versionCodes }) => ({ name, status, versionCodes }))));
      await request(token, 'DELETE', `${app}/edits/${edit}`);
      return;
    }
    if (isSubmit) {
      await submitDraft(token, edit, track, versionCode);
      return;
    }
    await uploadDraft(token, edit, track, notes, data.play.version);
  } catch (error) {
    await request(token, 'DELETE', `${app}/edits/${edit}`).catch(() => {});
    throw error;
  }
}

main().catch((error) => fail(error.stderr || error.message));
