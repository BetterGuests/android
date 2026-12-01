package com.betterguests.app.ui

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
import java.io.IOException
import kotlinx.coroutines.launch
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.betterguests.app.DebugTools
import com.betterguests.app.data.StaysSource
import com.betterguests.ui.BG
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.betterguests.ui.BGRow

private const val STAY_ROUTE = "stay/{id}"
private const val TRIP_ROUTE = "trip/{id}"
private const val THREAD_ROUTE = "thread/{id}"
private const val SEARCH_ROUTE = "search"
private const val BOOK_ROUTE = "book/{id}"
private const val LISTINGS_ROUTE = "hosting/listings"
private const val RESERVATION_ROUTE = "reservation/{id}"
private const val REQUESTS_ROUTE = "hosting/requests"
private const val GALLERY_ROUTE = "gallery"
private const val AUTH_ROUTE = "auth"
private const val NO_CONVERSATION = "Starting a conversation isn't in the app yet."

@Composable
fun AppShell(source: StaysSource, sessions: SessionProvider, startAtSignIn: Boolean = false) {
    val navigation = rememberNavController()
    val entry by navigation.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val explore = viewModel { ExploreViewModel(source) }
    val context = LocalContext.current
    val notify = { message: String -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
    val session by sessions.session.collectAsStateWithLifecycle()
    val hosting = (session as? Session.SignedIn)?.let { member ->
        viewModel(key = "hosting-${member.account.id}") {
            LoadViewModel { loadHosting(member.member, source) }
        }
    }
    val hostingState = hosting?.state?.collectAsStateWithLifecycle()?.value
    val hasListings = (hostingState as? Load.Ready)?.value?.overview?.listings?.isNotEmpty() == true
    val tabs = Tab.barFor(hasListings)
    val selected = when (route) {
        TRIP_ROUTE -> Tab.Trips
        LISTINGS_ROUTE, REQUESTS_ROUTE, RESERVATION_ROUTE -> Tab.Hosting.takeIf { it in tabs }
        else -> tabs.firstOrNull { it.route == route }
    }
    val signIn = {
        if (sessions.auth != null) {
            navigation.navigate(AUTH_ROUTE) { launchSingleTop = true }
        } else {
            sessions.signIn()?.let(notify) ?: Unit
        }
    }
    if (startAtSignIn) {
        LaunchedEffect(Unit) { signIn() }
    }
    val findStay = { navigation.openTab(Tab.Explore) }

    val backdrop = rememberHazeState()
    Box(Modifier.fillMaxSize()) {
        NavHost(
            navigation,
            startDestination = Tab.Explore.route,
            modifier = Modifier.fillMaxSize().hazeSource(backdrop).background(BG.colors.ground),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
        ) {
            composable(Tab.Explore.route) {
                ExploreScreen(
                    explore,
                    onOpenStay = { navigation.navigate("stay/$it") },
                    onSearch = { navigation.navigate(SEARCH_ROUTE) },
                    onSave = { notify("Saving needs sign in, which isn't in the app yet.") },
                )
            }
            composable(SEARCH_ROUTE) {
                SearchScreen(
                    initial = explore.criteria.value,
                    onClose = { navigation.popBackStack() },
                    onSearch = {
                        explore.criteria.value = it
                        navigation.popBackStack()
                    },
                )
            }
            composable(STAY_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                StayDetailScreen(
                    viewModel { StayViewModel(source, id) },
                    onBack = { navigation.popBackStack() },
                    onBook = { navigation.navigate("book/$id") },
                    onUnavailable = notify,
                )
            }
            composable(BOOK_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                val criteria = explore.criteria.value
                BookingScreen(
                    viewModel { LoadViewModel { loadBooking(source, id) } },
                    quotes = viewModel { QuoteViewModel(source, id) },
                    initialDates = criteria.dates,
                    initialParty = criteria.party,
                    signedIn = session is Session.SignedIn,
                    onClose = { navigation.popBackStack() },
                    onUnavailable = notify,
                )
            }
            composable(Tab.Trips.route) {
                MembersOnly(session, SignInPrompt.Trips, signIn) { member ->
                    TripsScreen(
                        viewModel(key = "trips-${member.account.id}") {
                            LoadViewModel { loadTrips(member.member, source) }
                        },
                        onOpenTrip = { navigation.navigate("trip/$it") },
                        onFindStay = findStay,
                    )
                }
            }
            composable(TRIP_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Trips, signIn) { member ->
                    val scope = rememberCoroutineScope()
                    TripDetailScreen(
                        viewModel(key = "trip-${member.account.id}-$id") {
                            LoadViewModel { loadTrip(member.member, source, id) }
                        },
                        onBack = { navigation.popBackStack() },
                        onOpenStay = { navigation.navigate("stay/$it") },
                        onMessage = { bookingId ->
                            scope.launch { openThread(member.member, bookingId, navigation, notify) }
                        },
                        onUnavailable = notify,
                    )
                }
            }
            composable(Tab.Messages.route) {
                MembersOnly(session, SignInPrompt.Messages, signIn) { member ->
                    MessagesScreen(
                        viewModel(key = "inbox-${member.account.id}") {
                            LoadViewModel { loadInbox(member.member, source) }
                        },
                        onOpen = { navigation.navigate("thread/$it") },
                        onFindStay = findStay,
                        onDelete = member.member::deleteConversation,
                        onUnavailable = notify,
                    )
                }
            }
            composable(THREAD_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Messages, signIn) { member ->
                    ThreadScreen(
                        viewModel(key = "thread-${member.account.id}-$id") {
                            LoadViewModel { loadThread(member.member, source, id) }
                        },
                        onDelete = { messageId -> member.member.deleteMessage(id, messageId) },
                        onBack = { navigation.popBackStack() },
                        onViewStay = { navigation.navigate("trip/$it") },
                        onOpenListing = { navigation.navigate("stay/$it") },
                        onOpenReservation = { navigation.navigate("reservation/$it") },
                        onUnavailable = notify,
                    )
                }
            }
            composable(Tab.Hosting.route) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) {
                    hosting?.let { model ->
                        HostingScreen(
                            model,
                            onOpenReservation = { navigation.navigate("reservation/$it") },
                            onOpenListings = { navigation.navigate(LISTINGS_ROUTE) },
                            onOpenStay = { navigation.navigate("stay/$it") },
                            onUnavailable = notify,
                            onOpenRequests = { navigation.navigate(REQUESTS_ROUTE) },
                        )
                    }
                }
            }
            composable(REQUESTS_ROUTE) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) { member ->
                    val messages = rememberHostThreadOpener(
                        member.member,
                        onFound = { navigation.navigate("thread/$it") },
                        onMissing = { notify(NO_CONVERSATION) },
                    )
                    val requests = viewModel(key = "requests-${member.account.id}") {
                        LoadViewModel { member.member.hostRequests() }
                    }
                    HostRequestsScreen(
                        requests,
                        viewModel(key = "decisions-${member.account.id}") { DecisionViewModel(member.member) },
                        member.member,
                        onBack = { navigation.popBackStack() },
                        onSettled = { decided ->
                            if (decided != null) {
                                requests.update { waiting -> waiting.filter { it.id != decided.id } }
                            }
                            requests.reload()
                            hosting?.reload()
                        },
                        onOpenReservation = { navigation.navigate("reservation/$it") },
                        messaging = messages.opening,
                        onMessage = messages.open,
                        onUnavailable = notify,
                    )
                }
            }
            composable(LISTINGS_ROUTE) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) {
                    hosting?.let { model ->
                        HostListingsScreen(
                            model,
                            onBack = { navigation.popBackStack() },
                            onOpenStay = { navigation.navigate("stay/$it") },
                            onUnavailable = notify,
                        )
                    }
                }
            }
            composable(RESERVATION_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Hosting, signIn) { member ->
                    val messages = rememberHostThreadOpener(
                        member.member,
                        onFound = { navigation.navigate("thread/$it") },
                        onMissing = { notify(NO_CONVERSATION) },
                    )
                    val reservation = viewModel(key = "reservation-${member.account.id}-$id") {
                        LoadViewModel { loadReservation(member.member, id) }
                    }
                    ReservationScreen(
                        reservation,
                        viewModel(key = "decision-${member.account.id}-$id") { DecisionViewModel(member.member) },
                        viewModel(key = "photos-${member.account.id}-$id") { PhotoReviewViewModel(member.member) },
                        member.member,
                        onBack = { navigation.popBackStack() },
                        onSettled = { decided ->
                            if (decided != null) {
                                reservation.update { it?.copy(booking = decided) }
                            }
                            reservation.reload { current, fresh -> current?.refreshedBy(fresh) ?: fresh }
                            hosting?.reload()
                        },
                        messaging = messages.opening,
                        onMessage = messages.open,
                        onUnavailable = notify,
                    )
                }
            }
            composable(Tab.Profile.route) {
                val controls = @Composable { DebugControls { navigation.navigate(GALLERY_ROUTE) } }
                val member = session as? Session.SignedIn
                if (member == null) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = tabBarClearance),
                    ) {
                        SignInState(SignInPrompt.Profile, signIn)
                        Box(Modifier.padding(horizontal = 16.dp)) { controls() }
                    }
                } else {
                    val profile = viewModel(key = "profile-${member.account.id}") {
                        LoadViewModel { loadProfile(member.member, source) }
                    }
                    ProfileScreen(
                        member.account,
                        profile,
                        onSave = sessions::saveProfile,
                        onSignOut = sessions::signOut,
                        onUnavailable = notify,
                        onFindStay = findStay,
                        onOpenStay = { navigation.navigate("stay/$it") },
                        debugControls = controls,
                    )
                }
            }
            sessions.auth?.let { auth ->
                composable(AUTH_ROUTE) {
                    AuthScreen(auth, onClose = { navigation.popBackStack(AUTH_ROUTE, inclusive = true) })
                }
            }
            DebugTools.gallery?.let { gallery -> composable(GALLERY_ROUTE) { gallery() } }
        }
        if (selected != null) {
            BottomBar(
                tabs,
                selected,
                onSelect = { navigation.openTab(it) },
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
                photoUrl = (session as? Session.SignedIn)?.account?.photoUrl,
            )
        }
    }
}

private suspend fun openThread(
    member: MemberSource,
    bookingId: String,
    navigation: NavHostController,
    notify: (String) -> Unit,
) {
    val thread = try {
        member.conversations().firstOrNull { it.stay?.bookingId == bookingId }
    } catch (_: IOException) {
        null
    }
    if (thread != null) {
        navigation.navigate("thread/${thread.id}")
    } else {
        notify(NO_CONVERSATION)
    }
}

private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private enum class SignInPrompt(@DrawableRes val art: Int, val title: String, val message: String) {
    Trips(R.drawable.empty_suitcase, "Sign in to view your trips", "Your dates, door codes and hosts live here."),
    Messages(R.drawable.empty_guests, "Sign in to view your messages", "Conversations with your hosts and guests live here."),
    Hosting(R.drawable.empty_guests, "Sign in to manage your hosting", "Requests, reservations and listings live here."),
    Profile(R.drawable.empty_guests, "Sign in to view your profile", "Your wishlists, listings and reviews live here."),
}

@Composable
private fun SignInState(prompt: SignInPrompt, onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(prompt.art, prompt.title, prompt.message, modifier, "Log in or sign up", onSignIn)
}

@Composable
private fun MembersOnly(
    session: Session,
    prompt: SignInPrompt,
    onSignIn: () -> Unit,
    content: @Composable (Session.SignedIn) -> Unit,
) {
    when (session) {
        is Session.SignedIn -> content(session)
        Session.SignedOut -> SignInState(prompt, onSignIn, Modifier.fillMaxSize().statusBarsPadding())
    }
}

@Composable
private fun DebugControls(onGallery: () -> Unit) {
    if (DebugTools.gallery == null) return
    Column(Modifier.fillMaxWidth()) {
        BGRow("Component gallery", onClick = onGallery)
    }
}
