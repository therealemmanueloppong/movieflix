# MovieFlix

**Will this movie be well rated?** Pick genres, a runtime and a release decade, and MovieFlix shows the predicted chance of an IMDb rating of 7.0 or higher, plus the factors that pushed the odds up or down. You can also browse and search 3,000 real movies and compare the prediction with the real rating.

**Live demo (runs in your browser): https://therealemmanueloppong.github.io/movieflix/**

It is one Kotlin Multiplatform codebase with a Compose Multiplatform UI that targets the web (Kotlin/Wasm) and Android. The model is trained in Python and its prediction math is ported to shared Kotlin, with unit tests that compare the Kotlin output with the Python output.

> The idea of a "movie success predictor" is a common one. All of the code, data pipeline, model, UI and text in this repository were written from scratch for this project.

## How accurate is it, honestly?

Measured on 9,700 movies that were held out of training (fixed seed 42, 80/20 split, 48,498 movies in total):

| | Accuracy | Log loss | ROC AUC |
|---|---|---|---|
| MovieFlix (logistic regression) | **75.9%** | 0.482 | 0.789 |
| Baseline: always guess "not well rated" | 71.6% | 0.597 (constant probability) | 0.5 |

So it beats the majority-class baseline by about 4.3 points of accuracy. That is a modest gain, and it is meant to be: the model only sees genres, runtime and release decade, and knows nothing about cast, director, budget or marketing. It estimates the odds for a *type* of movie, not for one specific film. The Browse tab lists the 3,000 most-voted titles; those skew toward high ratings, so the model looks worse there (about 60% correct) than on the full held-out set. Titles marked "held out" were never used for training. Exact numbers live in [`model/metrics.json`](model/metrics.json).

## How it works

1. **Data** (`model/train.py`): the IMDb non-commercial datasets `title.basics` and `title.ratings`. Keep non-adult feature films from 1920 to 2025 with a runtime of 40 to 300 minutes and at least 1,000 votes (48,498 titles). The label is "well rated": average rating of 7.0 or higher (28.5% of titles).
2. **Features**: one-hot genres (up to three per movie), one-hot release decade, and one-hot runtime bin (under 80, 80-94, 95-109, 110-124, 125-139, 140+ minutes).
3. **Model**: scikit-learn `LogisticRegression` (L2, C=1). Because every feature is one-hot, the prediction is just `sigmoid(intercept + sum of the active weights)`, which is why the factor bars in the app are exact, not an approximation. Decade and runtime weights are centered on the training average so a weight reads "better or worse than the typical movie"; this is folded into the intercept and does not change any prediction.
4. **Export**: weights go to `model.json`, a 3,000-title list goes to `movies.json` (both in `composeApp/src/commonMain/composeResources/files/`), and fixed test inputs with scikit-learn's own probabilities go to `model/golden.json`.
5. **Kotlin inference** (`composeApp/src/commonMain/kotlin/io/github/movieflix/Model.kt`): the same sigmoid math in common code. `PredictorTest` checks 40 golden cases (including runtime-bin edges and out-of-range years) against the Python output to 1e-6.

## Run it

You need JDK 17 or newer. Everything is free; nothing needs an account or API key.

```bash
# unit tests (Kotlin vs the Python golden outputs)
./gradlew :composeApp:jvmTest

# web app in your browser (dev server)
./gradlew :composeApp:wasmJsBrowserDevelopmentRun

# production web bundle (what GitHub Pages serves)
./gradlew :composeApp:wasmJsBrowserDistribution
# output: composeApp/build/dist/wasmJs/productionExecutable

# desktop window (handy for development)
./gradlew :composeApp:run

# Android debug APK (needs the Android SDK, see local.properties / ANDROID_HOME)
./gradlew :androidApp:assembleDebug
```

The web build uses Kotlin/Wasm, so it needs a browser with WasmGC support (current Chrome, Firefox and Safari 18.2 or newer).

### Retrain the model

```bash
cd model
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
mkdir -p raw && cd raw
curl -O https://datasets.imdbws.com/title.basics.tsv.gz
curl -O https://datasets.imdbws.com/title.ratings.tsv.gz
cd ..
.venv/bin/python -I train.py
```

This rewrites `model.json`, `movies.json`, `golden.json` and the generated Kotlin test data. The IMDb data is refreshed daily, so a retrain on newer data gives slightly different numbers than the ones above.

## Project layout

```
model/            Python training script, golden test cases, metrics
composeApp/       shared Kotlin: model, parsing, Compose UI (targets: wasmJs, jvm, android library)
androidApp/       thin Android application that hosts the shared UI
.github/          CI (tests, Android debug APK, web build) and GitHub Pages deployment
```

CI runs the Kotlin tests, builds the Android debug APK, and builds the web bundle on every push. Pushes to `main` also publish the web demo to GitHub Pages.

## Data and license

- Code: MIT, see [LICENSE](LICENSE).
- Data: [IMDb non-commercial datasets](https://developer.imdb.com/non-commercial-datasets/). The datasets are used under IMDb's personal and non-commercial terms. Information courtesy of IMDb (https://www.imdb.com). This is a non-commercial portfolio project. The raw dataset files are not in this repository. `movies.json` is a small derived sample (title, year, runtime, genres, average rating, vote count of 3,000 titles) bundled so the demo works offline; it is not covered by the MIT license, and it will be removed if IMDb asks.
