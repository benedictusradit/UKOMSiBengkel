package com.example.sibengkel2.ui.splash

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.example.sibengkel2.data.ApiRepository
import com.example.sibengkel2.data.ApiResult
import com.example.sibengkel2.R
import com.example.sibengkel2.data.BengkelConfig
import com.example.sibengkel2.databinding.FragmentSplashBinding

class SplashFragment : Fragment() {
    private var _binding: FragmentSplashBinding? = null
    private val binding get() = _binding!!
    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        _binding = FragmentSplashBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.appNameTextView.text = BengkelConfig.NAME
        viewLifecycleOwner.lifecycleScope.launch {
            if (!ApiRepository.hasToken()) {
                if (_binding != null) findNavController().navigate(R.id.action_splashFragment_to_loginFragment)
                return@launch
            }
            when (val result = ApiRepository.refreshMe()) {
                is ApiResult.Success -> {
                    if (_binding != null) findNavController().navigate(R.id.action_splashFragment_to_homeFragment)
                }
                is ApiResult.Error -> {
                    if (_binding != null) {
                        android.widget.Toast.makeText(requireContext(), result.error.message, android.widget.Toast.LENGTH_LONG).show()
                        findNavController().navigate(R.id.action_splashFragment_to_loginFragment)
                    }
                }
                is ApiResult.NetworkError -> {
                    if (_binding != null) {
                        android.widget.Toast.makeText(requireContext(), result.message, android.widget.Toast.LENGTH_LONG).show()
                        findNavController().navigate(R.id.action_splashFragment_to_loginFragment)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
