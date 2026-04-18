package com.ncu.acadamichub.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.firebase.auth.FirebaseAuth
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentLoginBinding

class LoginFragment : Fragment() {
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        setupUi()
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        if (FirebaseAuth.getInstance().currentUser != null) {
            findNavController().navigate(com.ncu.acadamichub.R.id.nav_home)
        }
    }

    private fun setupUi() {
        binding.loginButton.setOnClickListener {
            val email = binding.loginEmail.text.toString().trim()
            val password = binding.loginPassword.text.toString().trim()
            if (email.isBlank() || password.isBlank()) {
                toast("Enter email and password")
                return@setOnClickListener
            }

            FirebaseRepository.signIn(email, password) { ok, err ->
                requireActivity().runOnUiThread {
                    if (ok) {
                        findNavController().navigate(com.ncu.acadamichub.R.id.nav_home)
                    } else {
                        toast(err ?: "Login failed")
                    }
                }
            }
        }

        binding.goToSignup.setOnClickListener {
            findNavController().navigate(com.ncu.acadamichub.R.id.nav_signup)
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

