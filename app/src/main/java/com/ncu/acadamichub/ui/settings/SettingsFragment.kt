package com.ncu.acadamichub.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.MainActivity
import com.ncu.acadamichub.R
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentSettingsBinding
import com.ncu.acadamichub.util.UserAvatarLoader

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        setupUi()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            findNavController().navigate(R.id.nav_login)
            return
        }
        loadProfile()
    }

    private fun setupUi() {
        binding.settingsSaveButton.setOnClickListener {
            val name = binding.settingsName.text.toString().trim()
            val idNumber = binding.settingsIdNumber.text.toString().trim()
            val avatarUrl = binding.settingsAvatarUrl.text.toString().trim()
            val muted = binding.settingsMuteNotifications.isChecked

            if (name.isBlank()) {
                toast("Name cannot be empty")
                return@setOnClickListener
            }
            if (idNumber.isBlank()) {
                toast("ID number is required")
                return@setOnClickListener
            }

            FirebaseRepository.updateProfile(
                name = name,
                avatarUrl = avatarUrl,
                notificationsMuted = muted,
                idNumber = idNumber
            ) { ok, err ->
                requireActivity().runOnUiThread {
                    if (ok) {
                        toast("Saved")
                        bindAvatarPreview(avatarUrl, name)
                        (requireActivity() as? MainActivity)?.refreshNavHeader()
                    } else {
                        toast(err ?: "Save failed")
                    }
                }
            }
        }

        binding.settingsSignOut.setOnClickListener {
            FirebaseRepository.signOut()
            (requireActivity() as? MainActivity)?.applyGuestNavHeader()
            toast("Signed out")
            findNavController().navigate(
                R.id.nav_login,
                null,
                NavOptions.Builder()
                    .setPopUpTo(findNavController().graph.startDestinationId, true)
                    .setLaunchSingleTop(true)
                    .build()
            )
        }
    }

    private fun loadProfile() {
        FirebaseRepository.getCurrentProfile { profile ->
            if (profile == null) return@getCurrentProfile

            binding.settingsAuthStatus.text =
                "Signed in: ${profile.email} (${profile.role.uppercase()})"
            binding.settingsName.setText(profile.name)
            binding.settingsIdNumber.setText(profile.idNumber)
            binding.settingsAvatarUrl.setText(profile.avatarUrl)
            binding.settingsMuteNotifications.isChecked = profile.notificationsMuted

            bindAvatarPreview(profile.avatarUrl, profile.name)
        }
    }

    private fun bindAvatarPreview(storedUrl: String, displayName: String) {
        UserAvatarLoader.load(
            binding.settingsAvatarPreview,
            storedUrl.trim().ifBlank { null },
            displayName.ifBlank { binding.settingsName.text.toString() }
        )
    }

    private fun toast(msg: String) = Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
