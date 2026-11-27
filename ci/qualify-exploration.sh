#!/usr/bin/env bash
# Qualification d'un modèle pour l'exploration des documents (025, research.md R13), sur le corpus du
# mainteneur. Vrai Copilot : lancé à la main par le mainteneur, jamais en CI.
#   ci/qualify-exploration.sh claude-haiku-5.5
# Ajoute ou remplace l'entrée du modèle dans backend/src/main/resources/exploration/qualifications.json
# (mesures, date, empreinte de l'exploration et du corpus), à committer.
set -euo pipefail
cd "$(dirname "$0")/.."
model="${1:?usage : ci/qualify-exploration.sh <identifiant du modèle>}"

env -u JAVA_TOOL_OPTIONS ./mvnw -B -pl backend verify -Peval -DskipDependencyCheck \
  -Dtest=ExplorationQualificationEval -Dsurefire.failIfNoSpecifiedTests=false \
  -Dspecwriter.exploration.model="$model" -DargLine="-Dspecwriter.exploration.model=$model"

corpus="$(bash ci/check-eval.sh --corpus-fingerprint)"
python3 - "$corpus" <<'PY'
import json, sys
corpus = sys.argv[1]
result = json.load(open("backend/target/exploration-qualification.json", encoding="utf-8"))
path = "backend/src/main/resources/exploration/qualifications.json"
shipped = [q for q in json.load(open(path, encoding="utf-8")) if q["model"] != result["model"]]
shipped.append({k: result[k] for k in ("model", "recall", "fidelity", "anchors", "inventions", "cases", "date",
                                       "fingerprint")} | {"corpus": corpus})
shipped.sort(key=lambda q: q["model"])
open(path, "w", encoding="utf-8").write(json.dumps(shipped, ensure_ascii=False, indent=2) + "\n")
print(f"{result['model']} : rappel {result['recall']}, fidélité {result['fidelity']}, ancres {result['anchors']}, "
      f"inventions {result['inventions']} — {result['verdict']}")
PY
