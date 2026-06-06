package com.lynx.mobile.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lynx.mobile.R
import com.lynx.mobile.data.Channel
import com.lynx.mobile.data.User
import com.lynx.mobile.data.VoiceMessage
import com.lynx.mobile.data.displayLabel
import com.lynx.mobile.ui.theme.LoginLightColorScheme

private enum class HomeTab(val label: String) {
    Channels("Channels"),
    People("People"),
}

@Composable
fun LynxApp(viewModel: LynxViewModel = viewModel()) {
    val isInitializing by viewModel.isInitializing.collectAsState()
    val user by viewModel.user.collectAsState()

    when {
        isInitializing -> LoadingScreen()
        user == null -> LoginScreen(viewModel)
        else -> MainNavHost(viewModel)
    }
}

@Composable
fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF5F2EB)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.lynx_splash_logo),
            contentDescription = "Lynx",
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(32.dp),
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
fun LoginScreen(viewModel: LynxViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordConfirm by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var isRegister by remember { mutableStateOf(false) }
    val serverUrl by viewModel.serverUrl.collectAsState()
    var serverInput by remember { mutableStateOf(serverUrl) }
    val error by viewModel.error.collectAsState()
    val scrollState = rememberScrollState()

    MaterialTheme(colorScheme = LoginLightColorScheme) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F2EB))
                .verticalScroll(scrollState)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.lynx_splash_logo),
                contentDescription = "Lynx",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                contentScale = ContentScale.Fit,
            )

            OutlinedTextField(
            value = serverInput,
            onValueChange = { serverInput = it },
            label = { Text("Server URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        if (isRegister) {
            OutlinedTextField(
                value = firstName,
                onValueChange = { firstName = it },
                label = { Text("First name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = lastName,
                onValueChange = { lastName = it },
                label = { Text("Last name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                placeholder = { Text("jane_doe") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Spacer(Modifier.height(8.dp))
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )

        if (isRegister) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = passwordConfirm,
                onValueChange = { passwordConfirm = it },
                label = { Text("Confirm password") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(16.dp))

        Surface(
            onClick = {
                viewModel.clearError()
                viewModel.setServerUrl(serverInput)
                if (isRegister) {
                    viewModel.register(
                        email = email,
                        password = password,
                        passwordConfirm = passwordConfirm,
                        firstName = firstName,
                        lastName = lastName,
                        username = username,
                    ) {}
                } else {
                    viewModel.login(email, password) {}
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primary,
        ) {
            Text(
                if (isRegister) "Register" else "Login",
                modifier = Modifier.padding(vertical = 14.dp).fillMaxWidth(),
                color = MaterialTheme.colorScheme.onPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }

            TextButton(onClick = { isRegister = !isRegister }) {
                Text(
                    if (isRegister) "Have an account? Login" else "Need an account? Register",
                    color = Color(0xFF1264A3),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun MainNavHost(viewModel: LynxViewModel) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                onChannelSelected = { channel ->
                    navController.navigate(conversationRoute(channel.uuid, "#${channel.name}", false))
                },
                onPersonSelected = { person ->
                    viewModel.openDirectMessage(person) { channel ->
                        navController.navigate(
                            conversationRoute(channel.uuid, person.displayLabel(), true),
                        )
                    }
                },
                onProfileClick = { navController.navigate("profile") },
            )
        }
        composable("profile") {
            ProfileScreen(
                viewModel = viewModel,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate("home") {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable(
            route = "conversation/{channelId}/{title}/{isDirect}",
            arguments = listOf(
                navArgument("channelId") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType },
                navArgument("isDirect") { type = NavType.BoolType },
            ),
        ) { entry ->
            val channelId = entry.arguments?.getString("channelId") ?: return@composable
            val title = Uri.decode(entry.arguments?.getString("title") ?: "Conversation")
            val isDirect = entry.arguments?.getBoolean("isDirect") ?: false

            LaunchedChannelSelection(viewModel, channelId)

            ConversationScreen(
                viewModel = viewModel,
                channelId = channelId,
                title = title,
                isDirect = isDirect,
                onBack = {
                    viewModel.leaveConversation()
                    navController.popBackStack()
                },
            )
        }
    }
}

@Composable
private fun LaunchedChannelSelection(
    viewModel: LynxViewModel,
    channelId: String,
) {
    androidx.compose.runtime.LaunchedEffect(channelId) {
        viewModel.selectChannelById(channelId)
    }
}

private fun conversationRoute(channelId: String, title: String, isDirect: Boolean): String {
    return "conversation/$channelId/${Uri.encode(title)}/$isDirect"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: LynxViewModel,
    onBack: () -> Unit,
) {
    val user by viewModel.user.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.refreshProfile()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Profile") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        val profile = user
        if (profile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("Loading profile…")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        listOfNotNull(
                            profile.first_name?.firstOrNull()?.uppercaseChar(),
                            profile.last_name?.firstOrNull()?.uppercaseChar(),
                        ).joinToString("").ifBlank { "?" },
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        profile.displayLabel(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    profile.username?.takeIf { it.isNotBlank() }?.let { handle ->
                        Text(
                            "@$handle",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            ProfileField("First name", profile.first_name ?: "—")
            ProfileField("Last name", profile.last_name ?: "—")
            ProfileField("Username", profile.username?.let { "@$it" } ?: "—")
            ProfileField("Email", profile.email)

            Spacer(Modifier.weight(1f))

            Surface(
                onClick = { viewModel.logout() },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.error,
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onError,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Log out",
                        color = MaterialTheme.colorScheme.onError,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileField(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: LynxViewModel,
    onChannelSelected: (Channel) -> Unit,
    onPersonSelected: (User) -> Unit,
    onProfileClick: () -> Unit,
) {
    val user by viewModel.user.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val users by viewModel.users.collectAsState()
    val error by viewModel.error.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateChannel by remember { mutableStateOf(false) }
    var newChannelName by remember { mutableStateOf("") }
    var inviteSearchQuery by remember { mutableStateOf("") }
    var selectedInvitees by remember { mutableStateOf(listOf<User>()) }
    val searchResults by viewModel.searchResults.collectAsState()

    val publicChannels = remember(channels) { channels.filter { it.description != "direct" } }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.lynx_app_icon),
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            user?.displayLabel() ?: "",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onProfileClick) {
                        Icon(Icons.Default.Person, contentDescription = "Profile")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        floatingActionButton = {
            if (selectedTab == HomeTab.Channels.ordinal) {
                FloatingActionButton(
                    onClick = { showCreateChannel = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create channel")
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                HomeTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(tab.label, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) },
                    )
                }
            }

            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            when (selectedTab) {
                HomeTab.Channels.ordinal -> {
                    if (publicChannels.isEmpty()) {
                        EmptyState(
                            title = "No channels yet",
                            subtitle = "Tap + to create your first channel",
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            item {
                                SectionHeader("Your channels")
                            }
                            items(publicChannels, key = { it.uuid }) { channel ->
                                ChannelRow(
                                    channel = channel,
                                    onClick = { onChannelSelected(channel) },
                                )
                            }
                        }
                    }
                }
                HomeTab.People.ordinal -> {
                    if (users.isEmpty()) {
                        EmptyState(
                            title = "No teammates yet",
                            subtitle = "Other registered users will appear here",
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            item {
                                SectionHeader("Direct messages")
                            }
                            items(users, key = { it.uuid }) { person ->
                                PersonRow(
                                    person = person,
                                    onClick = { onPersonSelected(person) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateChannel) {
        androidx.compose.runtime.LaunchedEffect(inviteSearchQuery) {
            kotlinx.coroutines.delay(250)
            viewModel.searchUsers(inviteSearchQuery)
        }

        AlertDialog(
            onDismissRequest = {
                showCreateChannel = false
                newChannelName = ""
                inviteSearchQuery = ""
                selectedInvitees = emptyList()
                viewModel.clearSearchResults()
            },
            title = { Text("Create channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newChannelName,
                        onValueChange = { newChannelName = it },
                        label = { Text("Channel name") },
                        placeholder = { Text("general") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        "Invite people (optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (selectedInvitees.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            selectedInvitees.forEach { invitee ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(invitee.displayLabel(), style = MaterialTheme.typography.labelMedium)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove",
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    selectedInvitees = selectedInvitees.filter { it.uuid != invitee.uuid }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inviteSearchQuery,
                        onValueChange = { inviteSearchQuery = it },
                        label = { Text("Search people") },
                        placeholder = { Text("Type a name or email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    searchResults
                        .filter { candidate -> selectedInvitees.none { it.uuid == candidate.uuid } }
                        .take(5)
                        .forEach { candidate ->
                            PersonRow(
                                person = candidate,
                                onClick = {
                                    selectedInvitees = selectedInvitees + candidate
                                    inviteSearchQuery = ""
                                    viewModel.clearSearchResults()
                                },
                            )
                        }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newChannelName.isNotBlank()) {
                            val name = newChannelName.trim()
                            val memberUuids = selectedInvitees.map { it.uuid }
                            newChannelName = ""
                            inviteSearchQuery = ""
                            selectedInvitees = emptyList()
                            showCreateChannel = false
                            viewModel.clearSearchResults()
                            viewModel.createChannel(name, memberUuids) { channel ->
                                onChannelSelected(channel)
                            }
                        }
                    },
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateChannel = false
                        newChannelName = ""
                        inviteSearchQuery = ""
                        selectedInvitees = emptyList()
                        viewModel.clearSearchResults()
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        letterSpacing = 1.sp,
    )
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChannelRow(channel: Channel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Tag,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            channel.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PersonRow(person: User, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(person.displayLabel())
        Spacer(Modifier.width(12.dp))
        Column {
            Text(person.displayLabel(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                person.email,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PersonAvatar(name: String, size: Int = 40) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initial,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = (size / 2.5).sp,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    viewModel: LynxViewModel,
    channelId: String,
    title: String,
    isDirect: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val user by viewModel.user.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val members by viewModel.channelMembers.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val connected by viewModel.voiceConnected.collectAsState()
    val isTransmitting by viewModel.voiceTransmitting.collectAsState()
    val activeSpeakers by viewModel.voiceActiveSpeakers.collectAsState()
    val voiceError by viewModel.voiceError.collectAsState()
    val prefix = if (isDirect) "" else "#"
    var showMembers by remember { mutableStateOf(false) }
    var inviteSearchQuery by remember { mutableStateOf("") }
    var selectedInvitees by remember { mutableStateOf(listOf<User>()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isOwner = remember(members, user) {
        members.any { it.user_uuid == user?.uuid && it.role == "owner" }
    }

    androidx.compose.runtime.LaunchedEffect(showMembers, channelId) {
        if (showMembers && !isDirect) {
            viewModel.loadMembers(channelId)
        }
    }

    androidx.compose.runtime.LaunchedEffect(inviteSearchQuery) {
        kotlinx.coroutines.delay(250)
        viewModel.searchUsers(inviteSearchQuery)
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] == true
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    val canTalk = connected && hasMicPermission

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("$prefix$title", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Circle,
                                contentDescription = null,
                                tint = if (connected) Color(0xFF2BAC76) else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(8.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (connected) "Connected" else "Connecting…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (!isDirect) {
                        IconButton(onClick = { showMembers = true }) {
                            Icon(Icons.Default.Group, contentDescription = "Members")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            formatTalkingStatus(activeSpeakers)?.let { status ->
                TalkingStatusBanner(status)
            }

            voiceError?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (!hasMicPermission) {
                Text(
                    "Microphone permission is required to talk",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            if (messages.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    reverseLayout = true,
                ) {
                    items(messages.reversed(), key = { it.uuid }) { message ->
                        MessageCard(message, viewModel.senderName(message.sender_uuid))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            } else {
                Spacer(Modifier.weight(1f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                HoldToTalkButton(
                    enabled = canTalk,
                    isTransmitting = isTransmitting,
                    onPress = { viewModel.startPtt() },
                    onRelease = { viewModel.stopPtt() },
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    when {
                        !hasMicPermission -> "Allow microphone access to talk"
                        !connected -> "Connecting to voice…"
                        else -> "Hold to talk"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showMembers) {
        ModalBottomSheet(
            onDismissRequest = {
                showMembers = false
                inviteSearchQuery = ""
                selectedInvitees = emptyList()
                viewModel.clearSearchResults()
            },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    "Members (${members.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(12.dp))

                members.forEach { member ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PersonAvatar(member.display_name)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    member.display_name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (member.role == "owner") {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Owner",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                member.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isOwner && member.user_uuid != user?.uuid) {
                            TextButton(onClick = { viewModel.removeMember(channelId, member.user_uuid) }) {
                                Text("Remove")
                            }
                        }
                    }
                }

                if (isOwner) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                    Text(
                        "Invite people",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))

                    if (selectedInvitees.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            selectedInvitees.forEach { invitee ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(invitee.displayLabel(), style = MaterialTheme.typography.labelMedium)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove",
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    selectedInvitees = selectedInvitees.filter { it.uuid != invitee.uuid }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    OutlinedTextField(
                        value = inviteSearchQuery,
                        onValueChange = { inviteSearchQuery = it },
                        label = { Text("Search people") },
                        placeholder = { Text("Type a name or email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    searchResults
                        .filter { candidate ->
                            selectedInvitees.none { it.uuid == candidate.uuid } &&
                                members.none { it.user_uuid == candidate.uuid }
                        }
                        .take(5)
                        .forEach { candidate ->
                            PersonRow(
                                person = candidate,
                                onClick = {
                                    selectedInvitees = selectedInvitees + candidate
                                    inviteSearchQuery = ""
                                    viewModel.clearSearchResults()
                                },
                            )
                        }

                    if (selectedInvitees.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                viewModel.inviteMembers(
                                    channelId,
                                    selectedInvitees.map { it.uuid },
                                ) {
                                    selectedInvitees = emptyList()
                                    inviteSearchQuery = ""
                                    viewModel.clearSearchResults()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Invite selected")
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun HoldToTalkButton(
    enabled: Boolean,
    isTransmitting: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
) {
    val buttonColor = when {
        isTransmitting -> MaterialTheme.colorScheme.error
        enabled -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }

    Box(contentAlignment = Alignment.Center) {
        if (isTransmitting) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clip(CircleShape)
                    .background(buttonColor.copy(alpha = 0.25f)),
            )
        }
        Box(
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
                .background(buttonColor)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            onPress()
                            tryAwaitRelease()
                            onRelease()
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Mic,
                contentDescription = "Hold to talk",
                tint = Color.White,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

@Composable
private fun TalkingStatusBanner(status: String) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                Icons.Default.Mic,
                contentDescription = null,
                tint = Color(0xFF2BAC76),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                status,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private fun formatTalkingStatus(names: List<String>): String? {
    if (names.isEmpty()) return null
    return when (names.size) {
        1 -> "${names[0]} is talking..."
        2 -> "${names[0]} and ${names[1]} are talking..."
        else -> {
            val head = names.dropLast(1).joinToString(", ")
            "$head and ${names.last()} are talking..."
        }
    }
}

@Composable
fun MessageCard(message: VoiceMessage, senderName: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(senderName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Text(
                message.created_at.take(19).replace('T', ' '),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        message.transcript?.let {
            Text(it.text, style = MaterialTheme.typography.bodyMedium)
        } ?: Text("Voice message", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        message.translation?.let {
            Text(
                "[${it.target_language}] ${it.text}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (message.audio_expired) {
            Text("Audio expired", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}
