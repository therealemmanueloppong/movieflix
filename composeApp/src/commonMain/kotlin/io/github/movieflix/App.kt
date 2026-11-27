package io.github.movieflix

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import movieflix.composeapp.generated.resources.Res

private sealed interface LoadState {
    data object Loading : LoadState
    data class Failed(val message: String) : LoadState
    data class Ready(val predictor: Predictor, val movies: List<Movie>) : LoadState
}

/** What the user has chosen on the Predict screen. Shared so Browse can load a movie into it. */
class Inputs(genres: Set<String>, runtime: Int, decade: Int) {
    var genres by mutableStateOf(genres)
    var runtime by mutableStateOf(runtime)
    var decade by mutableStateOf(decade)
}

private val TABS = listOf("Predict", "Browse", "About")

@Composable
fun App() {
    MaterialTheme(colorScheme = ReelColors) {
        var state by remember { mutableStateOf<LoadState>(LoadState.Loading) }
        LaunchedEffect(Unit) {
            state = try {
                val modelText = Res.readBytes("files/model.json").decodeToString()
                val movieText = Res.readBytes("files/movies.json").decodeToString()
                withContext(Dispatchers.Default) {
                    LoadState.Ready(Predictor.fromJson(modelText), parseMovies(movieText))
                }
            } catch (e: Throwable) {
                LoadState.Failed(e.message ?: e.toString())
            }
        }

        Box(Modifier.fillMaxSize()) {
            when (val s = state) {
                LoadState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is LoadState.Failed -> Text("Could not load the model: ${s.message}", Modifier.align(Alignment.Center))
                is LoadState.Ready -> Main(s.predictor, s.movies)
            }
        }
    }
}

@Composable
private fun Main(predictor: Predictor, movies: List<Movie>) {
    var tab by remember { mutableStateOf(0) }
    val inputs = remember { Inputs(genres = setOf("Drama"), runtime = 110, decade = 2010) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                Text(
                    "MovieFlix",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp),
                )
                PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                    TABS.forEachIndexed { i, label ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                0 -> PredictScreen(predictor, inputs)
                1 -> BrowseScreen(predictor, movies, onTry = { movie ->
                    inputs.genres = movie.genres.filter { it in predictor.model.genres }.toSet()
                    inputs.runtime = movie.runtime.coerceIn(60, 220)
                    inputs.decade = predictor.decadeOf(movie.year)
                    tab = 0
                })
                else -> AboutScreen(predictor.model.metrics)
            }
        }
    }
}
