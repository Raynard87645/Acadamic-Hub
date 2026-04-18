package com.ncu.acadamichub.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.ncu.acadamichub.data.FirebaseRepository
import com.ncu.acadamichub.databinding.FragmentSignupBinding

class SignUpFragment : Fragment() {
    private var _binding: FragmentSignupBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSignupBinding.inflate(inflater, container, false)
        setupRoleSpinner()
        setupUi()
        return binding.root
    }

    private fun setupRoleSpinner() {
        val roles = listOf("student", "teacher")
        binding.signupRoleSpinner.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            roles
        )
    }

    private fun setupUi() {
        binding.signupButton.setOnClickListener {
            val name = binding.signupName.text.toString().trim()
            val idNumber = binding.signupIdNumber.text.toString().trim()
            val email = binding.signupEmail.text.toString().trim()
            val password = binding.signupPassword.text.toString().trim()
            val role = binding.signupRoleSpinner.selectedItem.toString()

            if (name.isBlank() || idNumber.isBlank() || email.isBlank() || password.isBlank() || role.isBlank()) {
                toast("Fill in all fields including ID number")
                return@setOnClickListener
            }
            if (password.length < 6) {
                toast("Password must be at least 6 characters")
                return@setOnClickListener
            }

            FirebaseRepository.signUp(
                name = name,
                email = email,
                password = password,
                role = role,
                idNumber = idNumber
            ) { ok, err ->
                requireActivity().runOnUiThread {
                    if (ok) {
                        findNavController().navigate(com.ncu.acadamichub.R.id.nav_home)
                    } else {
                        toast(err ?: "Sign up failed")
                    }
                }
            }
        }

        binding.goToLogin.setOnClickListener {
            findNavController().navigate(com.ncu.acadamichub.R.id.nav_login)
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

