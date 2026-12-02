#!/bin/sh
set -eu

cd "$(dirname "$0")"

PROJECT="$(node -p "JSON.parse(require('fs').readFileSync('.firebaserc', 'utf8')).projects.staging")"

if [ "$PROJECT" != "kalorie-test" ]; then
    echo "error: the staging alias points at '$PROJECT', not kalorie-test" >&2
    exit 1
fi

mkdir -p .staging
sed "s/kalorie-bf11c/$PROJECT/g" firestore.rules > .staging/firestore.rules

if grep -q "kalorie-bf11c" .staging/firestore.rules || ! grep -q "$PROJECT" .staging/firestore.rules; then
    echo "error: the production bucket was not replaced in .staging/firestore.rules" >&2
    exit 1
fi

firebase deploy --project "$PROJECT" --config firebase.staging.json --only "${1:-firestore,storage,functions}"
