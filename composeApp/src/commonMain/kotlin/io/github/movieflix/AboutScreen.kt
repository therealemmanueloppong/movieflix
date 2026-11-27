package io.github.movieflix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AboutScreen(m: Metrics) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("How accurate is it?", style = MaterialTheme.typography.titleMedium)
            Text(
                "On ${m.testTitles} movies the model never saw during training it is right ${percent(m.accuracy)} of the time. " +
                    "Always guessing the majority answer (not well rated) is right ${percent(m.baselineAccuracy)} of the time, " +
                    "so the model adds about ${((m.accuracy - m.baselineAccuracy) * 100).let { (it * 10).toInt() / 10.0 }} points. " +
                    "Its ROC AUC is ${m.rocAuc} (0.5 is a coin flip) and its log loss is ${m.logLoss} against ${m.baselineLogLoss} for a constant guess.",
            )
            Text(
                "The Browse tab lists the 3000 most-voted titles. Popular movies are rated higher than average, so the model " +
                    "tends to be less accurate there than on the full held-out set. Titles marked \"held out\" were never used for training.",
            )
            Text("What it can and cannot know", style = MaterialTheme.typography.titleMedium)
            Text(
                "It only sees genres, runtime and release decade. It knows nothing about cast, director, budget or marketing, " +
                    "so it estimates the odds for a type of movie, not for one specific film. Many great movies are rated below ${m.threshold}, and many ordinary ones above it.",
            )
            Text("The data", style = MaterialTheme.typography.titleMedium)
            Text(
                "${m.titles} feature films from the IMDb non-commercial datasets with at least ${m.minVotes} votes. " +
                    "\"Well rated\" means an average rating of ${m.threshold} or higher. " +
                    "Training used a fixed random seed (${m.seed}) and an 80/20 split. Information courtesy of IMDb (imdb.com), used for non-commercial purposes.",
            )
            Text("The model", style = MaterialTheme.typography.titleMedium)
            Text(
                "A logistic regression trained in Python with scikit-learn. Its weights are exported to JSON and the prediction runs " +
                    "in shared Kotlin code, so the same math powers the Android app and the web app. Unit tests compare the Kotlin " +
                    "output with the Python output on fixed inputs.",
            )
        }
    }
}
