package io.github.raiven4ever.minnow.ui.home

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.raiven4ever.minnow.R
import io.github.raiven4ever.minnow.android.TrainingController
import io.github.raiven4ever.minnow.android.TrainingController.Home
import io.github.raiven4ever.minnow.ui.components.Command
import io.github.raiven4ever.minnow.ui.components.Copy
import io.github.raiven4ever.minnow.ui.components.Heading
import io.github.raiven4ever.minnow.ui.components.Space
import io.github.raiven4ever.minnow.ui.components.Title
import io.github.raiven4ever.minnow.ui.theme.green
import io.github.raiven4ever.minnow.ui.theme.ink

@Composable
internal fun ColumnScope.HomeScreen(state: Home, controller: TrainingController, pick: () -> Unit) {
    Heading("minnow")
    Space()
    Title("Your training")
    Text(if (state.count < 0) "…" else state.count.toString(),
        color = green, fontSize = 36.sp, fontWeight = FontWeight.Black)
    Copy(if (state.count == 1) stringResource(R.string.position) else "Positions to train", ink)
    if (state.message.isNotEmpty()) Copy(state.message)
    else if (state.count == 0) Copy(stringResource(R.string.empty_queue))
    Space()
    Copy("You can also share a PGN from Chess.com.", size = 14)
    Command("Survive", primary = state.count > 0, enabled = state.count > 0) {
        controller.start(null)
    }
    Command("Import PGN", "upload_file", state.count == 0,
        enabled = state.count >= 0, click = pick)
}
