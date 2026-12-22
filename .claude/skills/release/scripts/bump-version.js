#!/usr/bin/env node
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '../../../..');
const files = {
  ios: path.join(root, 'iOS/Kalorie.xcodeproj/project.pbxproj'),
  android: path.join(root, 'Android/app/build.gradle.kts'),
};

function fail(message) {
  console.error(`error: ${message}`);
  process.exit(1);
}

function replaceOnce(text, pattern, replacement) {
  const count = (text.match(new RegExp(pattern, 'g')) ?? []).length;
  if (count !== 1) fail(`expected exactly one ${pattern}, found ${count}`);
  return text.replace(pattern, replacement);
}

function bumpIos(text, version, build) {
  let count = 0;
  const bumped = text.replace(/\t\t\tisa = XCBuildConfiguration;[\s\S]*?\n\t\t\};/g, (block) => {
    if (!block.includes('PRODUCT_BUNDLE_IDENTIFIER = antoni.Kalorie;')) return block;
    count += 1;
    return replaceOnce(
      replaceOnce(block, /MARKETING_VERSION = [^;]+;/, `MARKETING_VERSION = ${version};`),
      /CURRENT_PROJECT_VERSION = [^;]+;/,
      `CURRENT_PROJECT_VERSION = ${build};`,
    );
  });
  if (count !== 3) fail(`expected 3 app build configurations (Debug, Release, Staging), found ${count}`);
  return bumped;
}

function bumpAndroid(text, version, build) {
  const current = Number(text.match(/versionCode = (\d+)/)?.[1]);
  if (!(Number(build) > current)) fail(`versionCode must grow: current ${current}, requested ${build}`);
  return replaceOnce(
    replaceOnce(text, /versionCode = \d+/, `versionCode = ${build}`),
    /versionName = "[^"]+"/,
    `versionName = "${version}"`,
  );
}

const [platform, version, build] = process.argv.slice(2);
if (!files[platform] || !/^\d+(\.\d+){1,2}$/.test(version ?? '') || !/^[1-9]\d*$/.test(build ?? '')) {
  fail('usage: bump-version.js <ios|android> <version> <build>');
}

const before = fs.readFileSync(files[platform], 'utf8');
const after = (platform === 'ios' ? bumpIos : bumpAndroid)(before, version, build);
if (after === before) fail(`${platform} is already at ${version} (${build})`);
fs.writeFileSync(files[platform], after);
console.log(`${platform} bumped to ${version} (${build})`);
