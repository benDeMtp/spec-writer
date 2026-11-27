#!/usr/bin/env bash
# Évaluation LLM à jour et sans recul (T138, constitution §IV). Sans appel réseau ni jeton :
# - l'empreinte des prompts, du code LLM, du golden set, de la suite d'évaluation, de la version du
#   Copilot SDK et du modèle par défaut doit être celle de last-run.json ;
# - chaque score de last-run.json doit atteindre max(minimum, base - tolérance) de baseline.json.
# Même calcul que backend/src/test/java/fr/kawamind/eval/EvalFingerprint.java et EvalBaseline.java.
# --fingerprint : affiche l'empreinte courante et s'arrête.
set -euo pipefail
cd "$(dirname "$0")/.."

exec python3 - "$@" <<'PY'
import hashlib, json, os, re, sys

SOURCES = [
    "backend/src/main/resources/prompts",
    "backend/src/main/java/fr/kawamind/infrastructure/llm",
    "backend/src/test/resources/golden",
    "backend/src/test/resources/eval/prompts",
    "backend/src/test/java/fr/kawamind/eval",
]
EVAL = "backend/src/test/resources/eval"
RERUN = "relancer l'évaluation LLM (./mvnw -pl backend verify -Peval) et committer last-run.json"


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def read(path):
    with open(path, "rb") as f:
        return f.read()


def first(pattern, path):
    m = re.search(pattern, read(path).decode("utf-8"), re.MULTILINE)
    return m.group(1).strip() if m else ""


def fingerprint():
    files = []
    for source in SOURCES:
        for root, dirs, names in os.walk(source):
            dirs[:] = [d for d in dirs if not d.startswith(".")]
            files += [os.path.join(root, n).replace(os.sep, "/") for n in names if not n.startswith(".")]
    files.sort(key=lambda f: f.encode("utf-8"))
    manifest = "".join(f"{sha256(read(f))}  {f}\n" for f in files)
    manifest += "copilot-sdk=" + first(r"<copilot-sdk\.version>([^<]*)</copilot-sdk\.version>", "backend/pom.xml") + "\n"
    manifest += "default-model=" + first(r"^specwriter\.copilot\.model=(.*)$",
                                         "backend/src/main/resources/application.properties") + "\n"
    return sha256(manifest.encode("utf-8"))


def fail(message):
    print(f"ÉCHEC : {message}", file=sys.stderr)
    sys.exit(1)


QUALIFICATIONS = "backend/src/main/resources/exploration/qualifications.json"
CORPUS = "backend/src/test/resources/eval/exploration"


def exploration_fingerprint():
    """Même calcul que ExplorationFingerprint.of(consigne, QualificationThresholds.DEFAULT) (025, R12)."""
    prompt = read("backend/src/main/resources/prompts/explore-document.txt").decode("utf-8")
    return sha256(("schema=1\nrecall=0.95\nfidelity=1.0\ninventions=0\nprompt=" + prompt).encode("utf-8"))


def corpus_fingerprint():
    files = sorted(os.path.join(r, n).replace(os.sep, "/") for r, _, ns in os.walk(CORPUS) for n in ns)
    return sha256("".join(f"{sha256(read(f))}  {f}\n" for f in files).encode("utf-8"))


def check_qualifications():
    """Qualifications livrées à refaire si la consigne, le schéma, les seuils ou le corpus ont changé."""
    shipped = json.loads(read(QUALIFICATIONS)) if os.path.exists(QUALIFICATIONS) else []
    stale = [q["model"] for q in shipped
             if q.get("fingerprint") != exploration_fingerprint() or q.get("corpus") != corpus_fingerprint()]
    if stale:
        print("Qualifications à refaire (ci/qualify-exploration.sh <modèle>) : " + ", ".join(stale))
    elif shipped:
        print(f"Qualifications de l'exploration à jour : {', '.join(q['model'] for q in shipped)}")


current = fingerprint()
if sys.argv[1:] == ["--exploration-fingerprint"]:
    print(exploration_fingerprint())
    sys.exit(0)
if sys.argv[1:] == ["--corpus-fingerprint"]:
    print(corpus_fingerprint())
    sys.exit(0)
check_qualifications()
if sys.argv[1:] == ["--fingerprint"]:
    print(current)
    sys.exit(0)

if not os.path.exists(f"{EVAL}/last-run.json"):
    fail(f"{EVAL}/last-run.json absent : {RERUN}")
last = json.loads(read(f"{EVAL}/last-run.json"))
baseline = json.loads(read(f"{EVAL}/baseline.json"))

if last.get("fingerprint") != current:
    fail(f"les prompts, le code LLM, le golden set, la version du Copilot SDK ou le modèle par défaut ont changé "
         f"depuis la dernière évaluation ({last.get('date', '?')}) : {RERUN}")

failed = False
for metric, minimum in baseline["minimum"].items():
    required = max(minimum, baseline["scores"].get(metric, 0) - baseline.get("tolerance", 0))
    score = last.get("scores", {}).get(metric)
    if score is None or score + 1e-9 < required:
        print(f"ÉCHEC : {metric} = {score}, attendu au moins {required:.4f} (baseline.json)", file=sys.stderr)
        failed = True
    else:
        print(f"{metric} = {score} (minimum {required:.4f})")
if failed:
    sys.exit(1)
print(f"Évaluation à jour : {last['date']}, modèle {last.get('model')}, Copilot CLI {last.get('copilotCli')}, "
      f"{last.get('runs')} exécutions")
PY
