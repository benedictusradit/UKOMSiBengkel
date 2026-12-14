package com.example.sibengkel2

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import androidx.navigation.NavOptions
import com.example.sibengkel2.data.ApiClient
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.TokenStore
import com.example.sibengkel2.databinding.ActivityMainBinding
import android.widget.Toast

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiRepository.initialize(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment.navController
        ApiClient.onUnauthorized = {
            if (!isFinishing && !isDestroyed && navController.currentDestination?.id != R.id.loginFragment) {
                Toast.makeText(this, "Sesi berakhir, silakan login lagi", Toast.LENGTH_LONG).show()
                navController.navigate(
                    R.id.loginFragment,
                    null,
                    NavOptions.Builder()
                        .setPopUpTo(navController.graph.id, true)
                        .build()
                )
            }
        }

        binding.bottomNavigation.setupWithNavController(navController)
        
        // Hide bottom navigation on certain destinations
        navController.addOnDestinationChangedListener { _, destination, _ ->
            when (destination.id) {
                R.id.splashFragment,
                R.id.loginFragment,
                R.id.registerFragment,
                R.id.paymentFragment,
                R.id.paymentMethodsFragment,
                R.id.snapCheckoutFragment,
                R.id.paymentResultFragment -> {
                    binding.bottomNavigation.visibility = View.GONE
                }
                else -> {
                    binding.bottomNavigation.visibility = View.VISIBLE
                }
            }
            val authScreen = destination.id == R.id.loginFragment ||
                destination.id == R.id.registerFragment
            val barColor = getColor(
                if (authScreen) R.color.secondary_dark else R.color.navigation_background
            )
            window.statusBarColor = barColor
            window.navigationBarColor = barColor
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        return navController.navigateUp() || super.onSupportNavigateUp()
    }
}
