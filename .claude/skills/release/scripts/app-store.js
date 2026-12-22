#!/usr/bin/env node
const crypto = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { fail, readNotes, storeNotes } = require('./store-notes');

const appId = '6823155404';
const locales = { en: 'en-US', sk: 'sk', cs: 'cs' };
const editableStates = ['PREPARE_FOR_SUBMISSION', 'DEVELOPER_REJECTED', 'REJECTED', 'METADATA_REJECTED', 'INVALID_BINARY'];
const buildWaitMinutes = 45;
const credentials = path.join(os.homedir(), '.appstoreconnect');

function accessToken() {
  const { keyId, issuerId } = JSON.parse(fs.readFileSync(path.join(credentials, 'kalorie.json'), 'utf8'));
  const key = fs.readFileSync(path.join(credentials, 'private_keys', `AuthKey_${keyId}.p8`));
  const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
  const head = encode({ alg: 'ES256', kid: keyId, typ: 'JWT' });
  const payload = encode({ iss: issuerId, iat: now, exp: now + 600, aud: 'appstoreconnect-v1' });
  const signature = crypto.sign('sha256', Buffer.from(`${head}.${payload}`), { key, dsaEncoding: 'ieee-p1363' });
  return `${head}.${payload}.${signature.toString('base64url')}`;
}

async function request(method, url, data) {
  const response = await fetch(`https://api.appstoreconnect.apple.com/v1/${url}`, {
    method,
    headers: { Authorization: `Bearer ${accessToken()}`, ...(data && { 'Content-Type': 'application/json' }) },
    body: data && JSON.stringify({ data }),
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`${method} ${url}: ${response.status} ${text}`);
  return text ? JSON.parse(text).data : null;
}

function relationship(type, id) {
  return { data: { type, id } };
}

async function findVersion(version) {
  const versions = await request('GET', `apps/${appId}/appStoreVersions?filter[platform]=IOS&limit=20`);
  const editable = versions.find(({ attributes }) => editableStates.includes(attributes.appVersionState));
  const match = versions.find(({ attributes }) => attributes.versionString === version);
  if (match && match !== editable) throw new Error(`version ${version} is ${match.attributes.appVersionState}, it cannot be edited`);
  if (editable && !match) throw new Error(`version ${editable.attributes.versionString} is still open in App Store Connect`);
  return match;
}

async function waitForBuild(version, build) {
  const query = `builds?filter[app]=${appId}&filter[version]=${build}&filter[preReleaseVersion.version]=${version}`;
  for (let minute = 0; minute < buildWaitMinutes; minute += 1) {
    const [found] = await request('GET', query);
    const state = found?.attributes.processingState;
    if (state === 'VALID') return found;
    if (state === 'FAILED' || state === 'INVALID') throw new Error(`build ${version} (${build}) is ${state}`);
    await new Promise((resolve) => setTimeout(resolve, 60_000));
  }
  throw new Error(`build ${version} (${build}) was not processed in ${buildWaitMinutes} minutes`);
}

async function prepare(version, build, notes) {
  let target = await findVersion(version);
  const found = await waitForBuild(version, build);
  if (target) {
    await request('PATCH', `appStoreVersions/${target.id}`, {
      type: 'appStoreVersions', id: target.id, attributes: { releaseType: 'MANUAL' },
    });
  } else {
    target = await request('POST', 'appStoreVersions', {
      type: 'appStoreVersions',
      attributes: { platform: 'IOS', versionString: version, releaseType: 'MANUAL' },
      relationships: { app: relationship('apps', appId) },
    });
  }
  const localizations = await request('GET', `appStoreVersions/${target.id}/appStoreVersionLocalizations`);
  for (const { language, text } of notes) {
    const locale = locales[language.key];
    const localization = localizations.find(({ attributes }) => attributes.locale === locale);
    if (!localization) throw new Error(`version ${version} has no ${locale} localization`);
    await request('PATCH', `appStoreVersionLocalizations/${localization.id}`, {
      type: 'appStoreVersionLocalizations', id: localization.id, attributes: { whatsNew: text },
    });
  }
  await request('PATCH', `appStoreVersions/${target.id}/relationships/build`, { type: 'builds', id: found.id });
  console.log(`${version} (${build}) is ready in App Store Connect with a manual release, not sent for review`);
}

async function openSubmission(versionId) {
  const [open] = await request('GET', `reviewSubmissions?filter[app]=${appId}&filter[platform]=IOS&filter[state]=READY_FOR_REVIEW`);
  if (!open) {
    const created = await request('POST', 'reviewSubmissions', {
      type: 'reviewSubmissions', attributes: { platform: 'IOS' }, relationships: { app: relationship('apps', appId) },
    });
    return { id: created.id, hasVersion: false };
  }
  const items = await request('GET', `reviewSubmissions/${open.id}/items?include=appStoreVersion`);
  if (items.some(({ relationships }) => relationships?.appStoreVersion?.data?.id !== versionId)) {
    throw new Error('an open review submission in App Store Connect holds other items, finish it there');
  }
  return { id: open.id, hasVersion: items.length > 0 };
}

async function submit(version) {
  const target = await findVersion(version);
  if (!target) throw new Error(`version ${version} does not exist in App Store Connect`);
  if (target.attributes.releaseType !== 'MANUAL') throw new Error(`version ${version} is not set to a manual release`);
  if (!(await request('GET', `appStoreVersions/${target.id}/build`))) throw new Error(`version ${version} has no build`);
  const submission = await openSubmission(target.id);
  if (!submission.hasVersion) {
    await request('POST', 'reviewSubmissionItems', {
      type: 'reviewSubmissionItems',
      relationships: {
        reviewSubmission: relationship('reviewSubmissions', submission.id),
        appStoreVersion: relationship('appStoreVersions', target.id),
      },
    });
  }
  await request('PATCH', `reviewSubmissions/${submission.id}`, {
    type: 'reviewSubmissions', id: submission.id, attributes: { submitted: true },
  });
  console.log(`${version} is sent for review, its release stays manual`);
}

async function check() {
  const versions = await request('GET', `apps/${appId}/appStoreVersions?filter[platform]=IOS&limit=3`);
  for (const { attributes } of versions) {
    console.log(attributes.versionString, attributes.appVersionState, attributes.releaseType);
  }
}

async function main() {
  const [input, value] = process.argv.slice(2);
  if (input === '--check') return check();
  if (input === '--submit' && value) return submit(value);
  if (!input || input.startsWith('--') || !/^\d+$/.test(value ?? '')) {
    fail('usage: app-store.js <notes.json> <build> | --check | --submit <version>');
  }
  const data = readNotes(input);
  return prepare(data.appStore.version, value, storeNotes(data, 'appStore'));
}

main().catch((error) => fail(error.message));
