package com.betterguests.app.ui

import android.os.Bundle
import android.widget.Toast
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.ListingReads
import com.betterguests.app.data.parseDay
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Stay
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.createSavedStateHandle
import com.betterguests.app.data.AndroidPhotoFiles
import com.betterguests.app.data.CheckoutEntry
import com.betterguests.app.data.checkoutRoute
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.betterguests.app.data.webPageUrl
import com.betterguests.app.BuildConfig
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.betterguests.app.DebugTools
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.WishlistState
import kotlinx.coroutines.flow.MutableStateFlow
import com.betterguests.ui.BG
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.betterguests.ui.BGRow

private const val STAY_ROUTE = "stay/{id}"
private const val TRIP_ROUTE = "trip/{id}"
private const val CHECKOUT_ROUTE = "trip/{id}/checkout?from={from}"
private const val REVIEWS_STUB = "Reviews aren't in the app yet."
private const val THREAD_ROUTE = "thread/{id}"
private const val SEARCH_ROUTE = "search"
private const val BOOK_ROUTE = "book/{id}?from={from}&until={until}"
private const val STAY_MAP_ROUTE = "map/{id}"
private const val MAP_ROUTE = "map"
private const val WEB_ROUTE = "web/{slug}"
private const val LISTINGS_ROUTE = "hosting/listings"
private const val RESERVATION_PREFIX = "reservation/"
private const val REQUESTS_ROUTE = "hosting/requests"
private const val DISCOUNTS_ROUTE = "hosting/discounts"
private const val GALLERY_ROUTE = "gallery"
private const val AUTH_ROUTE = "auth"
private const val HOSTING_ROUTE = "hosting"
private const val SAVED_ROUTE = "saved/{id}"

@Composable
fun AppShell(
    source: StaysSource,
    reads: ListingReads,
    sessions: SessionProvider,
    startAtSignIn: Boolean = false,
    startRoute: String? = null,
) {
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
    val wishlistStore = (session as? Session.SignedIn)?.let { member ->
        viewModel(key = "wishlists-${member.account.id}") { WishlistsViewModel(member.member.wishlists) }.store
    }
    val noWishlists = remember { MutableStateFlow(WishlistState()) }
    val wishlistState by (wishlistStore?.state ?: noWishlists).collectAsStateWithLifecycle()
    val savedIds = remember(wishlistState) { wishlistState.items.flatMapTo(HashSet()) { it.stayIds } }
    LaunchedEffect(wishlistStore) { wishlistStore?.load() }
    val staysLoad by explore.stays.collectAsStateWithLifecycle()
    val notices = remember { NoticeState() }
    val scope = rememberCoroutineScope()
    val tabs = Tab.entries
    val selected = when (route) {
        SAVED_ROUTE -> Tab.Wishlists
        TRIP_ROUTE -> Tab.Trips
        HOSTING_ROUTE, LISTINGS_ROUTE, REQUESTS_ROUTE, DISCOUNTS_ROUTE -> Tab.Profile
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
    val saving = remember(wishlistStore) { WishlistSaving(wishlistStore, scope, notices, signIn) }
    val saveStay = { stay: Stay -> saving.toggle(stay.id, stay.cardPhotos.firstOrNull()) }
    val findStay = { navigation.openTab(Tab.Explore) }
    val photoFiles = remember(context) { AndroidPhotoFiles(context.applicationContext) }
    val openPage = { slug: String -> navigation.navigate("web/$slug") }
    var reservationId by rememberSaveable { mutableStateOf<String?>(null) }

    if (startRoute != null) {
        LaunchedEffect(Unit) {
            if (startRoute.startsWith(RESERVATION_PREFIX)) {
                reservationId = startRoute.removePrefix(RESERVATION_PREFIX)
            } else {
                navigation.navigate(startRoute)
            }
        }
    }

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
                    savedIds = savedIds,
                    onSave = saveStay,
                    onMap = { navigation.navigate(MAP_ROUTE) },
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
                val signedIn = session as? Session.SignedIn
                val opener = rememberThreadOpener(signedIn?.member) { navigation.navigate("thread/$it") }
                val owned = (hostingState as? Load.Ready)?.value?.overview?.listings?.any { it.id == id } == true
                StayDetailScreen(
                    viewModel { ListingViewModel(source, reads, id) },
                    quotes = viewModel(key = "quote-$id-${signedIn?.account?.id}") {
                        QuoteViewModel(source, id, signedIn?.member)
                    },
                    searchDates = explore.criteria.value.dates,
                    onBack = { navigation.popBackStack() },
                    onBook = { navigation.navigate("book/$id?from=${it.start}&until=${it.end}") },
                    onOpenMap = { navigation.navigate("map/$id") },
                    onUnavailable = notify,
                    saved = id in savedIds,
                    onSave = saveStay,
                    onMessageHost = {
                        if (signedIn == null) signIn() else opener.aboutListing(id)
                    }.takeUnless { owned },
                    openingChat = opener.opening,
                )
            }
            composable(MAP_ROUTE) {
                MapSearchScreen(
                    explore,
                    onBack = { navigation.popBackStack() },
                    onSearch = { navigation.navigate(SEARCH_ROUTE) },
                    onOpenStay = { navigation.navigate("stay/$it") },
                )
            }
            composable(STAY_MAP_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                StayMapScreen(
                    viewModel { LoadViewModel { source.stay(id) } },
                    viewModel { NearbyViewModel(reads, id) },
                    onBack = { navigation.popBackStack() },
                    onNotice = notify,
                )
            }
            composable(WEB_ROUTE) { destination ->
                val slug = destination.arguments?.getString("slug").orEmpty()
                WebPageScreen(
                    webPageUrl(BuildConfig.WEB_BASE_URL, slug),
                    BuildConfig.WEB_BASE_URL,
                    onBack = { navigation.popBackStack() },
                    onScreen = { screen ->
                        val tab = Tab.entries.firstOrNull { it.route == screen }
                        if (tab != null) navigation.openTab(tab) else navigation.navigate(screen)
                    },
                    onNotice = notify,
                )
            }
            composable(BOOK_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                val criteria = explore.criteria.value
                val signedInMember = session as? Session.SignedIn
                BookingScreen(
                    viewModel { LoadViewModel { loadBooking(source, id) } },
                    quotes = viewModel(key = "quote-$id-${signedInMember?.account?.id}") {
                        QuoteViewModel(source, id, signedInMember?.member)
                    },
                    initialDates = datesFrom(destination.arguments, criteria.dates),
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
                        realtime = member.member.realtime,
                        onOpenTrip = { navigation.navigate("trip/$it") },
                        onFindStay = findStay,
                        onReview = { notify(REVIEWS_STUB) },
                    )
                }
            }
            composable(TRIP_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Trips, signIn) { member ->
                    val opener = rememberThreadOpener(member.member) { navigation.navigate("thread/$it") }
                    TripDetailScreen(
                        viewModel(key = "trip-${member.account.id}-$id") {
                            LoadViewModel { loadTrip(member.member, source, id) }
                        },
                        viewModel(key = "trip-actions-${member.account.id}-$id") {
                            TripActionsViewModel(member.member)
                        },
                        member.member.realtime,
                        messaging = opener.opening,
                        onHostBooking = {
                            navigation.popBackStack(TRIP_ROUTE, inclusive = true)
                            reservationId = it
                        },
                        links = TripDetailLinks(
                            onOpenStay = { navigation.navigate("stay/$it") },
                            onMessage = opener.aboutBooking,
                            onCheckout = { navigation.navigate(checkoutRoute(it)) },
                            onPhotos = { navigation.navigate(checkoutRoute(it, CheckoutEntry.Photos)) },
                            onNotice = notify,
                            onBack = { navigation.popBackStack() },
                        ),
                    )
                }
            }
            composable(
                CHECKOUT_ROUTE,
                arguments = listOf(navArgument("from") { nullable = true }),
            ) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                val from = CheckoutEntry.from(destination.arguments?.getString("from"))
                MembersOnly(session, SignInPrompt.Trips, signIn) { member ->
                    CheckoutScreen(
                        viewModel(key = "checkout-${member.account.id}-$id") {
                            val memory = SavedStateMemory(createSavedStateHandle())
                            CheckoutViewModel(member.member, id, memory, photoFiles, from)
                        },
                        onClose = { navigation.backToTrip(id) },
                        onNotice = notify,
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
                        realtime = member.member.realtime,
                        onDelete = member.member::deleteConversation,
                        onPin = member.member::pinConversation,
                    )
                }
            }
            composable(THREAD_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Messages, signIn) { member ->
                    ThreadScreen(
                        viewModel(key = "thread-${member.account.id}-$id") {
                            ThreadViewModel(member.member, source, id, threadDrafts, "${member.account.id}/$id")
                        },
                        member.member.realtime,
                        onBack = { navigation.popBackStack() },
                        onViewStay = { navigation.navigate("trip/$it") },
                        onOpenListing = { navigation.navigate("stay/$it") },
                        onOpenReservation = { reservationId = it },
                        onNotice = notify,
                    )
                }
            }
            composable(HOSTING_ROUTE) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) {
                    hosting?.let { model ->
                        HostingScreen(
                            model,
                            onOpenReservation = { reservationId = it },
                            onOpenListings = { navigation.navigate(LISTINGS_ROUTE) },
                            onOpenStay = { navigation.navigate("stay/$it") },
                            onUnavailable = notify,
                            onOpenRequests = { navigation.navigate(REQUESTS_ROUTE) },
                            onOpenDiscounts = { navigation.navigate(DISCOUNTS_ROUTE) },
                            onBack = { navigation.popBackStack() },
                        )
                    }
                }
            }
            composable(REQUESTS_ROUTE) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) { member ->
                    val messages = rememberThreadOpener(member.member) { navigation.navigate("thread/$it") }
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
                        onOpenReservation = { reservationId = it },
                        messaging = messages.opening,
                        onMessage = messages.aboutBooking,
                        onUnavailable = notify,
                    )
                }
            }
            composable(DISCOUNTS_ROUTE) {
                MembersOnly(session, SignInPrompt.Hosting, signIn) { member ->
                    val tiers = viewModel(key = "discounts-${member.account.id}") {
                        LoadViewModel { member.member.discountTiers() }
                    }
                    DiscountsScreen(
                        tiers,
                        onSave = { member.member.saveDiscountTiers(it).also { saved -> tiers.update { saved } } },
                        onBack = { navigation.popBackStack() },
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
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            AboutRows(openPage)
                            controls()
                        }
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
                        onOpenHosting = if (hasListings) ({ navigation.navigate(HOSTING_ROUTE) }) else null,
                        onOpenStay = { navigation.navigate("stay/$it") },
                        onOpenPage = openPage,
                        debugControls = controls,
                    )
                }
            }
            composable(Tab.Wishlists.route) {
                MembersOnly(session, SignInPrompt.Wishlists, signIn) {
                    wishlistStore?.let { store ->
                        WishlistsScreen(
                            store,
                            staysLoad,
                            notices,
                            onOpenList = { navigation.navigate("saved/$it") },
                            onFindStay = findStay,
                        )
                    }
                }
            }
            composable(SAVED_ROUTE) { destination ->
                val id = destination.arguments?.getString("id").orEmpty()
                MembersOnly(session, SignInPrompt.Wishlists, signIn) {
                    wishlistStore?.let { store ->
                        SavedWishlistScreen(
                            store,
                            id,
                            staysLoad,
                            onRetryStays = explore::refresh,
                            notices = notices,
                            onBack = { navigation.popBackStack() },
                            onOpenStay = { navigation.navigate("stay/$it") },
                            onFindStay = findStay,
                        )
                    }
                }
            }
            sessions.auth?.let { auth ->
                composable(AUTH_ROUTE) {
                    AuthScreen(auth, onClose = { navigation.popBackStack(AUTH_ROUTE, inclusive = true) })
                }
            }
            DebugTools.gallery?.let { gallery -> composable(GALLERY_ROUTE) { gallery() } }
        }
        (session as? Session.SignedIn)?.let { member ->
            reservationId?.let { id ->
                key(id) {
                    ReservationSheet(onClose = { reservationId = null }) { dismiss ->
                        val messages = rememberThreadOpener(member.member) {
                            reservationId = null
                            navigation.navigate("thread/$it")
                        }
                        val reservation = viewModel(key = "reservation-${member.account.id}-$id") {
                            LoadViewModel { loadReservation(member.member, id) }
                        }
                        ReservationScreen(
                            reservation,
                            viewModel(key = "decision-${member.account.id}-$id") { DecisionViewModel(member.member) },
                            viewModel(key = "photos-${member.account.id}-$id") { PhotoReviewViewModel(member.member) },
                            member.member,
                            onBack = dismiss,
                            onSettled = { decided ->
                                if (decided != null) {
                                    reservation.update { it?.copy(booking = decided) }
                                }
                                reservation.reload { current, fresh -> current?.refreshedBy(fresh) ?: fresh }
                                hosting?.reload()
                            },
                            messaging = messages.opening,
                            onMessage = messages.aboutBooking,
                            onUnavailable = notify,
                        )
                    }
                }
            }
        }
        (session as? Session.SignedIn)?.let { member ->
            CashBackCelebration(
                viewModel(key = "celebration-${member.account.id}") { CelebrationViewModel(member.member) },
                member.member,
                onReadReview = { notify(REVIEWS_STUB) },
            )
        }
        WishlistLayer(
            saving,
            wishlistStore,
            (staysLoad as? Load.Ready)?.value.orEmpty().coverPhotos(),
            onViewWishlists = { navigation.openTab(Tab.Wishlists) },
        )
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

private fun datesFrom(arguments: Bundle?, otherwise: DateSelection): DateSelection {
    val start = arguments?.getString("from")?.let(::parseDay)
    val end = arguments?.getString("until")?.let(::parseDay)
    return if (start == null || end == null) otherwise else DateSelection(start, end)
}

private fun NavHostController.backToTrip(id: String) {
    if (previousBackStackEntry?.destination?.route == TRIP_ROUTE) {
        popBackStack()
    } else {
        navigate("trip/$id") { popUpTo(CHECKOUT_ROUTE) { inclusive = true } }
    }
}

private fun NavHostController.openTab(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private enum class SignInPrompt(@DrawableRes val art: Int, val title: String) {
    Trips(R.drawable.empty_suitcase, "Sign in to view your trips"),
    Messages(R.drawable.empty_guests, "Sign in to view your messages"),
    Hosting(R.drawable.empty_guests, "Sign in to manage your hosting"),
    Profile(R.drawable.empty_guests, "Sign in to view your profile"),
    Wishlists(R.drawable.empty_oak_leaf, "Sign in to view your wishlists"),
}

@Composable
private fun SignInState(prompt: SignInPrompt, onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(prompt.art, prompt.title, modifier = modifier, actionLabel = "Log in or sign up", onAction = onSignIn)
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
