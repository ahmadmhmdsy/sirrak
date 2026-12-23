# 92 — Adding a model to the catalogue

The catalogue is data, not code: one JSON entry in `app/src/main/assets/catalog/models_catalogue.json` adds a
model to Library → Models and its card. This page walks through every place an entry touches. Models are
**never bundled** — the reader downloads or imports the file, so the catalogue row is metadata, a licence
declaration and a download source. Sirrak itself is never the distributor of the weights.

Before you start, read [docs/29-small-models-council.md](29-small-models-council.md) for the supported model
families and formats, [docs/30-arabic-terminology.md](30-arabic-terminology.md) for the Arabic naming rules
that govern model cards, and [docs/59-decision-record-licence-and-refusals.md](59-decision-record-licence-and-refusals.md)
for the licence classes and what is refused. Do not add a model whose licence is not clear, whose source is
not a stable public repository, or whose file cannot be verified.

## 1. Choose and verify the file

1. Pick one GGUF file with an open, redistributable/downloadable licence. Record the upstream repository
   (`repo`, in `owner/name` form) and the exact `fileName` in it.
2. Download the file once and compute the facts the card promises:
   - `sha256` — hex SHA-256 of the exact file;
   - `sizeBytes` — exact byte length;
   - `parameterLabel`, `quantization`, `contextTokens`, `architecture`, `layerCount`, `headCount`,
     `kvHeadCount`, `embeddingLength` — from the GGUF metadata (the probe code in `:core:models` knows the
     keys; do not guess);
   - `ramMb` (working memory the model needs) and `minRamMb` (device RAM below which the app should not
     recommend it) — based on the measured or documented footprint;
   - `languages` (e.g. `["ar", "en"]`), `licence` (the SPDX-style name when one exists, otherwise the
     licence's own name), `licenceId` (the registry id you will add in step 3), `licenceUrl` (an
     `https://` page showing the licence/source), `gated` (true when the upstream repository requires
     accepting terms or a token), and `tokensPerSecondHint` if you have a measured figure on the reference
     hardware; omit or lower it rather than inventing a number.
3. A vision model needs a `visionProjector` object (`repo`, `fileName`, `sizeBytes`, `sha256`) pointing
   at its separate `mmproj-*.gguf`; both files are downloaded. An experimental model (still under
   evaluation, not recommended) sets `"experimental": true`; the card then labels it.

## 2. Add the catalogue entry

Open `app/src/main/assets/catalog/models_catalogue.json`. The file is
`{ "schemaVersion": 1, "models": [ ... ] }`. Follow the shape of an existing row; this is the shipped
Qwen2.5 0.5B row, which is a plain text model:

```json
{
  "id": "qwen2.5-0.5b-instruct-q4_k_m",
  "displayName": "Qwen2.5 0.5B Instruct",
  "repo": "Qwen/Qwen2.5-0.5B-Instruct-GGUF",
  "fileName": "qwen2.5-0.5b-instruct-q4_k_m.gguf",
  "sizeBytes": 491400032,
  "sha256": "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
  "parameterLabel": "0.5B",
  "quantization": "Q4_K_M",
  "contextTokens": 32768,
  "architecture": "qwen2",
  "layerCount": 24,
  "headCount": 14,
  "kvHeadCount": 2,
  "embeddingLength": 896,
  "ramMb": 700,
  "minRamMb": 3072,
  "licence": "Apache-2.0",
  "licenceId": "qwen2.5-instruct",
  "licenceUrl": "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF",
  "gated": false,
  "languages": ["ar", "en"],
  "descriptionKey": "catalogue_qwen05b",
  "tokensPerSecondHint": 14
}
```

For a vision model add the projector block instead of a bare file, as `smolvlm-500m-instruct-q8_0` does:

```json
"visionProjector": {
  "repo": "ggml-org/SmolVLM-500M-Instruct-GGUF",
  "fileName": "mmproj-SmolVLM-500M-Instruct-Q8_0.gguf",
  "sizeBytes": 108783360,
  "sha256": "d1eb8b6b23979205fdf63703ed10f788131a3f812c7b1f72e0119d5d81295150"
}
```

Rules the validator and tests enforce:

- `id` is unique and stable; it is the key recorded in saved state and download rows. Never reuse an id for a
  different file. `fileName` is the exact name in `repo`.
- `licence`, `licenceUrl` (an `https://` URL), `quantization`, `contextTokens > 0`, `languages`
  (non-empty), `repo`, `sizeBytes > 0` and `sha256` are required by the schema and by
  `ModelCardSchemaTest`.
- `licenceId` must match a `kind: "model"`, `bundled: false` entry in
  `app/src/main/assets/config/licences.json` (step 3).
- Do not include Kotlin, URLs, prompts, or per-model behaviour in the catalogue: the card renders only these
  fields plus a `descriptionKey` string. Model-specific prompt/template facts come from the GGUF or from
  the existing model-control config, not from a new code branch.

## 3. Declare the licence

Add one entry to `app/src/main/assets/config/licences.json` (or reuse an existing model entry such as
`qwen2.5-instruct` when the licence and source are the same). A model entry looks like:

```json
{
  "id": "my-model",
  "name": "My Model Instruct",
  "licence": "Apache-2.0",
  "kind": "model",
  "copyright": "Copyright 2026 Example Authors",
  "url": "https://huggingface.co/example/my-model-GGUF",
  "licenceUrl": "https://www.apache.org/licenses/LICENSE-2.0",
  "bundled": false,
  "note": "Model weights are downloaded by the user after the licence is shown in the catalogue.",
  "licenceClass": "permissive"
}
```

- `id` must equal the catalogue `licenceId`.
- `kind` is `"model"` and `bundled` is `false`: user-downloaded weights are never packaged or listed in
  `bundledPaths`. `LicenceCatalogueAssetTest` fails a catalogue row whose licence id is missing, not a
  model entry, or bundled, and the release scan fails if a model entry slips into the APK payload.
- `licenceClass` is the class from docs/59 (`permissive`, `custom`, or a refusal class for anything that
  cannot ship). A custom licence must carry its real terms in `note`/URLs; do not relabel a restricted
  licence as permissive.
- Adding a registry entry changes the generated `NOTICE` and `sbom.cdx.json`. Run the drift test; when it
  reports drift it writes the expected document to `app/build/reports/sbom-expected.json`. Update `NOTICE`
  and `sbom.cdx.json` from that expected output, not by hand-counting, and commit them with the registry
  entry (same rule as [CONTRIBUTING.md](../CONTRIBUTING.md#licence-registry)).

## 4. Write the card copy in both languages

`descriptionKey` names a string resource rendered on the card. Add it to the module that owns the model
card, which is `:feature:models`:

- Arabic: `feature/models/src/main/res/values/strings.xml`
- English: `feature/models/src/main/res/values-en/strings.xml`

Keep the two files in parity (same resource names). The description should state the real trade-off in one
line (size/quality/Arabic ability), following docs/30 terminology and the claim rules in
`scripts/check-copy.ps1`: no absolute network/privacy claims, no unmeasured performance promises. Do not
edit generated files or put the string in Kotlin.

## 5. Run the checks

From the repository root with `JAVA_HOME` (JDK 21) and `ANDROID_HOME` set:

```powershell
# catalogue schema, GGUF probe metadata, fit/recommendation and download logic (pure JVM)
.\gradlew :core:models:testDebugUnitTest

# the asset tests that read the shipped catalogue and licence registry
.\gradlew :app:testLibreDebugUnitTest --tests "app.sirrak.ModelCardSchemaTest" `
  --tests "app.sirrak.LicenceCatalogueAssetTest" --tests "app.sirrak.CatalogueOrderTest" `
  --tests "app.sirrak.ModelParameterCatalogTest" --tests "app.sirrak.InstalledMatchTest"

# copy lint (AR/EN parity, unused resources, banned claim phrases)
pwsh -File scripts/check-copy.ps1

# store/launch assets still validate
pwsh -File scripts/validate-store.ps1
```

Run the full `:app:testLibreDebugUnitTest` and lint before opening a pull request if your change could touch
anything else. If you also changed code (not just data), add a JVM test that fails on the new row's failure
mode rather than a test that repeats the column values; `CatalogueJsonTest` in `:core:models` is the place
for schema/validation rules.

## 6. Limits and what not to do

- Do not commit a model file, a projector file or a cache of model bytes. The APK grows only by the metadata
  row and its string.
- Do not add a model that needs a licence click-through the app cannot honestly present, or a gated repo that
  cannot be downloaded without a token path the app supports. `gated: true` is shown on the card; network
  access is declared as the existing `model_download` / `hf_search` endpoints in `app.json`, so adding a
  model does not add an endpoint.
- Do not claim a model is "recommended" or quote a speed without a measured figure on the reference device.
  Quality claims belong to the docs record (e.g. docs/37, docs/84), not the card.
- The catalogue is not a marketplace: no accounts, ratings, reviews or telemetry. A model the app cannot
  download from its declared open source or that breaks device fit is left out, not hidden behind a flag.
