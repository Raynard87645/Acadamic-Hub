package com.ncu.acadamichub

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import com.google.android.material.badge.BadgeDrawable
import com.google.android.material.badge.BadgeUtils
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.navigation.NavigationView
import androidx.navigation.findNavController
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.NavigationUI
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.drawerlayout.widget.DrawerLayout
import androidx.appcompat.app.AppCompatActivity
import com.ncu.acadamichub.databinding.ActivityMainBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.util.UserAvatarLoader

class MainActivity : AppCompatActivity() {

    private lateinit var appBarConfiguration: AppBarConfiguration
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private var toolbarNotificationBadge: BadgeDrawable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.appBarMain.toolbar)
        binding.appBarMain.fab.hide()
        val drawerLayout: DrawerLayout = binding.drawerLayout
        val navView: NavigationView = binding.navView
        navController = findNavController(R.id.nav_host_fragment_content_main)

        appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.nav_home,
                R.id.nav_courses,
                R.id.nav_notifications,
                R.id.nav_office_hours,
                R.id.nav_settings
            ),
            drawerLayout
        )
        setupActionBarWithNavController(navController, appBarConfiguration)

        navController.addOnDestinationChangedListener { _, destination, _ ->
            when (destination.id) {
                R.id.nav_login, R.id.nav_signup -> applyGuestNavHeader()
                else -> refreshNavHeader()
            }
            invalidateOptionsMenu()
        }

        navView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_logout -> {
                    FirebaseAuth.getInstance().signOut()
                    applyGuestNavHeader()
                    navController.navigate(
                        R.id.nav_login,
                        null,
                        NavOptions.Builder()
                            .setPopUpTo(navController.graph.startDestinationId, true)
                            .setLaunchSingleTop(true)
                            .build()
                    )
                    drawerLayout.closeDrawers()
                    true
                }
                else -> {
                    val handled = NavigationUI.onNavDestinationSelected(item, navController)
                    if (handled) drawerLayout.closeDrawers()
                    handled
                }
            }
        }
        ensureAuthenticated()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        if (toolbarNotificationBadge == null) {
            val badge = BadgeDrawable.create(this)
            toolbarNotificationBadge = badge
            BadgeUtils.attachBadgeDrawable(badge, binding.appBarMain.toolbar, R.id.action_notifications)
            badge.isVisible = false
        }
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val user = FirebaseAuth.getInstance().currentUser
        val dest = navController.currentDestination?.id
        val onAuthScreen = dest == R.id.nav_login || dest == R.id.nav_signup
        menu.findItem(R.id.action_notifications)?.isVisible = user != null && !onAuthScreen
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_notifications -> {
                navController.navigate(R.id.nav_notifications)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        val navController = findNavController(R.id.nav_host_fragment_content_main)
        return navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
    }

    override fun onResume() {
        super.onResume()
        ensureAuthenticated()
        val dest = navController.currentDestination?.id
        if (dest != R.id.nav_login && dest != R.id.nav_signup) {
            refreshNavHeader()
            binding.appBarMain.toolbar.post { refreshNotificationBadges() }
        } else {
            clearNotificationBadges()
        }
    }

    fun applyGuestNavHeader() {
        val header = binding.navView.getHeaderView(0)
        header.findViewById<TextView>(R.id.nav_header_title).text = getString(R.string.app_name)
        header.findViewById<TextView>(R.id.nav_header_subtitle).text =
            getString(R.string.nav_header_subtitle)
        header.findViewById<ShapeableImageView>(R.id.nav_header_avatar)
            .setImageResource(R.drawable.ic_avatar_placeholder)
    }

    /** Call after profile / avatar URL changes (e.g. from Settings). */
    fun refreshNavHeader() {
        updateNavHeader()
    }

    /** Call when notification list changes (e.g. after add/delete in Notifications screen). */
    fun refreshNotificationBadges() {
        if (FirebaseAuth.getInstance().currentUser == null) {
            clearNotificationBadges()
            return
        }
        FirebaseRepository.loadNotificationBadgeCount { count, muted ->
            runOnUiThread { applyNotificationBadges(count, muted) }
        }
    }

    private fun clearNotificationBadges() {
        applyNotificationBadges(0, muted = true)
    }

    private fun applyNotificationBadges(count: Int, muted: Boolean) {
        val show = !muted && count > 0
        val n = count.coerceAtMost(99)
        val countLabel = if (count > 99) "99+" else n.toString()

        toolbarNotificationBadge?.let { b ->
            b.isVisible = show
            if (show) b.number = n
        }

        val navItem = binding.navView.menu.findItem(R.id.nav_notifications)
        navItem.title = getString(R.string.menu_notifications)

        fun bindDrawerCount() {
            val actionView = navItem.actionView ?: return
            val countView = actionView.findViewById<TextView>(R.id.nav_drawer_notification_count)
                ?: return
            if (show) {
                countView.visibility = View.VISIBLE
                countView.text = countLabel
            } else {
                countView.visibility = View.GONE
            }
        }
        bindDrawerCount()
        binding.navView.post { bindDrawerCount() }
    }

    private fun ensureAuthenticated() {
        val user = FirebaseAuth.getInstance().currentUser
        val currentId = navController.currentDestination?.id
        val isAuthScreen = currentId == R.id.nav_login || currentId == R.id.nav_signup

        if (user == null) {
            if (!isAuthScreen) {
                navController.navigate(
                    R.id.nav_login,
                    null,
                    NavOptions.Builder()
                        .setPopUpTo(navController.graph.startDestinationId, false)
                        .build()
                )
            }
        } else {
            if (isAuthScreen) {
                navController.navigate(
                    R.id.nav_home,
                    null,
                    NavOptions.Builder()
                        .setPopUpTo(navController.graph.startDestinationId, true)
                        .build()
                )
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun updateNavHeader() {
        val header = binding.navView.getHeaderView(0)
        val titleView = header.findViewById<TextView>(R.id.nav_header_title)
        val subtitleView = header.findViewById<TextView>(R.id.nav_header_subtitle)
        val avatarView = header.findViewById<ShapeableImageView>(R.id.nav_header_avatar)

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            applyGuestNavHeader()
            return
        }

        FirebaseFirestore.getInstance().collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                val role = doc.getString("role") ?: "student"
                titleView.text = doc.getString("name") ?: (user.displayName ?: getString(R.string.app_name))
                subtitleView.text = "${user.email ?: "Signed in"} • ${role.uppercase()}"
                val fromProfile = doc.getString("avatarUrl")?.trim().orEmpty()
                val displayName = doc.getString("name") ?: (user.displayName ?: getString(R.string.app_name))
                UserAvatarLoader.load(avatarView, fromProfile.ifBlank { null }, displayName)
            }
            .addOnFailureListener {
                titleView.text = user.displayName ?: getString(R.string.app_name)
                subtitleView.text = user.email ?: "Signed in"
                UserAvatarLoader.load(
                    avatarView,
                    null,
                    user.displayName ?: getString(R.string.app_name)
                )
            }
    }
}
