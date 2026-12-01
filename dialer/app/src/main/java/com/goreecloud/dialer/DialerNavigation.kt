package com.goreecloud.dialer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.goreecloud.ui.material3.GoreeDestination
import com.goreecloud.ui.material3.GoreeFloatingNavigationBar

@Composable
internal fun DialerNavigation(selected: String, onSelect: (String) -> Unit) {
    // Parent Android View has already applied system bar padding.
    Box(Modifier.fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars),
        contentAlignment = Alignment.Center) {
        GoreeFloatingNavigationBar(
            destinations = listOf(
                GoreeDestination("keypad", "Keypad") { Icon(painterResource(R.drawable.nav_keypad), null) },
                GoreeDestination("recents", "Recents") { Icon(painterResource(R.drawable.nav_recents), null) },
                GoreeDestination("contacts", "Contacts") { Icon(painterResource(R.drawable.nav_contacts), null) },
                GoreeDestination("settings", "Settings") { Icon(painterResource(R.drawable.nav_settings), null) }
            ),
            selectedId = selected, onDestinationSelected = onSelect,
            modifier = Modifier.widthIn(max = 560.dp)
        )
    }
}
