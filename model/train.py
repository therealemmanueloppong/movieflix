"""Train the MovieFlix model and export JSON assets.

Usage:  python -I train.py   (from the model/ folder; needs raw/ IMDb files, see README)

Everything is deterministic: fixed random seed, fixed split.
"""
import json
import math
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import log_loss, roc_auc_score
from sklearn.model_selection import train_test_split

SEED = 42
MIN_VOTES = 1000          # ignore titles that few people have rated
THRESHOLD = 7.0           # "well rated" means IMDb average rating >= 7.0
YEAR_MIN, YEAR_MAX = 1920, 2025
RUNTIME_MIN, RUNTIME_MAX = 40, 300
RUNTIME_BINS = [(0, 79), (80, 94), (95, 109), (110, 124), (125, 139), (140, 9999)]
BUNDLE_SIZE = 3000        # titles shipped inside the app
HERE = Path(__file__).resolve().parent
OUT = HERE.parent / "composeApp" / "src" / "commonMain" / "composeResources" / "files"


def runtime_bin(minutes: int) -> int:
    for i, (lo, hi) in enumerate(RUNTIME_BINS):
        if lo <= minutes <= hi:
            return i
    raise ValueError(minutes)


def decade_of(year: int) -> int:
    year = min(max(year, YEAR_MIN), YEAR_MAX)
    return year // 10 * 10


def load() -> pd.DataFrame:
    basics = pd.read_csv(
        HERE / "raw" / "title.basics.tsv.gz", sep="\t", na_values="\\N", dtype=str,
        usecols=["tconst", "titleType", "primaryTitle", "isAdult", "startYear", "runtimeMinutes", "genres"],
    )
    ratings = pd.read_csv(HERE / "raw" / "title.ratings.tsv.gz", sep="\t", na_values="\\N")
    basics = basics[(basics.titleType == "movie") & (basics.isAdult == "0")]
    basics = basics.dropna(subset=["startYear", "runtimeMinutes", "genres"])
    df = basics.merge(ratings, on="tconst")
    df["year"] = df.startYear.astype(int)
    df["runtime"] = df.runtimeMinutes.astype(int)
    df = df[(df.numVotes >= MIN_VOTES) & df.year.between(YEAR_MIN, YEAR_MAX)
            & df.runtime.between(RUNTIME_MIN, RUNTIME_MAX)]
    df = df.sort_values("tconst").reset_index(drop=True)   # stable order before the split
    df["genre_list"] = df.genres.str.split(",")
    df["good"] = (df.averageRating >= THRESHOLD).astype(int)
    return df


def main() -> None:
    df = load()
    genres = sorted({g for gl in df.genre_list for g in gl})
    decades = list(range(YEAR_MIN // 10 * 10, YEAR_MAX // 10 * 10 + 1, 10))
    n_g, n_d, n_r = len(genres), len(decades), len(RUNTIME_BINS)
    g_idx = {g: i for i, g in enumerate(genres)}

    def encode(genre_list, runtime, year):
        x = np.zeros(n_g + n_d + n_r)
        for g in genre_list:
            x[g_idx[g]] = 1.0
        x[n_g + decades.index(decade_of(year))] = 1.0
        x[n_g + n_d + runtime_bin(runtime)] = 1.0
        return x

    X = np.vstack([encode(g, r, y) for g, r, y in zip(df.genre_list, df.runtime, df.year)])
    y = df.good.to_numpy()
    idx_train, idx_test = train_test_split(np.arange(len(df)), test_size=0.2, random_state=SEED, stratify=y)

    clf = LogisticRegression(C=1.0, max_iter=2000, random_state=SEED)
    clf.fit(X[idx_train], y[idx_train])

    p_test = clf.predict_proba(X[idx_test])[:, 1]
    acc = float(((p_test >= 0.5).astype(int) == y[idx_test]).mean())
    majority = int(round(y[idx_train].mean()))   # majority class of the TRAIN labels
    baseline = float((y[idx_test] == majority).mean())
    prior = float(y[idx_train].mean())
    metrics = {
        "seed": SEED,
        "titles": int(len(df)),
        "trainTitles": int(len(idx_train)),
        "testTitles": int(len(idx_test)),
        "positiveRate": round(float(y.mean()), 4),
        "accuracy": round(acc, 4),
        "baselineAccuracy": round(baseline, 4),
        "rocAuc": round(float(roc_auc_score(y[idx_test], p_test)), 4),
        "logLoss": round(float(log_loss(y[idx_test], p_test)), 4),
        "baselineLogLoss": round(float(log_loss(y[idx_test], np.full(len(idx_test), prior))), 4),
        "minVotes": MIN_VOTES,
        "threshold": THRESHOLD,
    }

    # Center the always-on groups (decade, runtime) on their training-set average so
    # that a weight reads as "better or worse than the typical movie". This does not
    # change any prediction: the shift is folded into the intercept.
    w = clf.coef_[0].copy()
    b = float(clf.intercept_[0])
    Xtr = X[idx_train]
    for lo, hi in ((n_g, n_g + n_d), (n_g + n_d, n_g + n_d + n_r)):
        freq = Xtr[:, lo:hi].mean(axis=0)
        mean_w = float((freq * w[lo:hi]).sum())
        w[lo:hi] -= mean_w
        b += mean_w

    def predict(genre_list, runtime, year) -> float:
        z = b + float(encode(genre_list, runtime, year) @ w)
        return 1.0 / (1.0 + math.exp(-z))

    # sanity: centred weights reproduce sklearn exactly
    chk = clf.predict_proba(X[idx_test[:50]])[:, 1]
    mine = np.array([predict(df.genre_list[i], df.runtime[i], df.year[i]) for i in idx_test[:50]])
    assert np.allclose(chk, mine, atol=1e-9), "centering changed the model"

    r8 = lambda v: round(float(v), 8)
    model = {
        "intercept": r8(b),
        "genres": {g: r8(w[i]) for i, g in enumerate(genres)},
        "decades": {str(d): r8(w[n_g + i]) for i, d in enumerate(decades)},
        "runtimeBins": [
            {"label": ("under 80 min" if lo == 0 else f"{lo}+ min" if hi == 9999 else f"{lo}-{hi} min"),
             "min": lo, "max": hi, "weight": r8(w[n_g + n_d + i])}
            for i, (lo, hi) in enumerate(RUNTIME_BINS)
        ],
        "yearMin": YEAR_MIN, "yearMax": YEAR_MAX,
        "metrics": metrics,
    }

    # bundled movie list: most-voted titles, flag the ones in the held-out test split
    is_test = np.zeros(len(df), dtype=int)
    is_test[idx_test] = 1
    top = df.assign(test=is_test).sort_values(["numVotes", "tconst"], ascending=[False, True]).head(BUNDLE_SIZE)
    movies = [
        [r.primaryTitle, int(r.year), int(r.runtime), "|".join(r.genre_list), float(r.averageRating),
         int(r.numVotes), int(r.test)]
        for r in top.itertuples()
    ]

    # golden cases: probabilities from scikit-learn itself (not from my own formula)
    rng = np.random.default_rng(SEED)
    cases = []
    fixed = [
        (["Drama"], 79, 1919), (["Drama"], 80, 1920), (["Comedy", "Romance"], 94, 1999),
        (["Comedy", "Romance"], 95, 2000), (["Action", "Adventure", "Sci-Fi"], 124, 2025),
        (["Horror"], 140, 2030), (["Documentary"], 40, 1950), (["Animation", "Family"], 300, 2015),
        (["Crime", "Drama", "Thriller"], 109, 1975), (["Western"], 125, 1960), (["Drama"], 110, 2024),
    ]
    for _ in range(29):
        k = int(rng.integers(1, 4))
        gl = sorted(rng.choice(genres, size=k, replace=False).tolist())
        fixed.append((gl, int(rng.integers(RUNTIME_MIN, RUNTIME_MAX + 1)), int(rng.integers(1900, 2031))))
    for gl, rt, yr in fixed:
        x = encode(gl, rt, yr)
        p = float(clf.predict_proba(x.reshape(1, -1))[0, 1])
        cases.append({"genres": gl, "runtime": rt, "year": yr, "probability": round(p, 10)})

    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "model.json").write_text(json.dumps(model, indent=1) + "\n")
    (OUT / "movies.json").write_text(json.dumps(movies, separators=(",", ":"), ensure_ascii=False))
    golden = {"tolerance": 1e-6, "cases": cases}
    (HERE / "golden.json").write_text(json.dumps(golden, indent=1) + "\n")
    # The Kotlin tests embed the golden file as a source string (no resource loading needed).
    gen = HERE.parent / "composeApp" / "src" / "commonTest" / "kotlin" / "io" / "github" / "movieflix"
    gen.mkdir(parents=True, exist_ok=True)
    (gen / "GoldenData.kt").write_text(
        "package io.github.movieflix\n\n// GENERATED by model/train.py - do not edit.\n"
        "const val GOLDEN_JSON: String = \"\"\"" + json.dumps(golden, separators=(",", ":")).replace("$", "\\${'$'}") + "\"\"\"\n"
        "\nconst val MODEL_JSON: String = \"\"\"" + json.dumps(model, separators=(",", ":")).replace("$", "\\${'$'}") + "\"\"\"\n"
    )
    (HERE / "metrics.json").write_text(json.dumps(metrics, indent=1) + "\n")
    print(json.dumps(metrics, indent=1))
    print("top positive:", sorted(model["genres"].items(), key=lambda kv: -kv[1])[:5])
    print("top negative:", sorted(model["genres"].items(), key=lambda kv: kv[1])[:5])
    print("decades:", model["decades"])
    print("runtime:", [(b_["label"], b_["weight"]) for b_ in model["runtimeBins"]])


if __name__ == "__main__":
    main()
