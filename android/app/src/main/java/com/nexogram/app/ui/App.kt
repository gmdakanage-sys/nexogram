package com.nexogram.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun NexoApp(vm: AuthViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()

    BackHandler(enabled = state.step == Step.Code) { vm.backToEmail() }

    Crossfade(targetState = state.step, label = "step") { step ->
        when (step) {
            Step.Email -> EmailScreen(state, vm::onEmailChange, vm::sendCode)
            Step.Code -> CodeScreen(state, vm::onCodeChange, vm::backToEmail, vm::resendCode)
            Step.Name -> NameScreen(state, vm::onNameChange, vm::submitName)
            Step.Home -> HomeScreen(state, vm::logout)
        }
    }
}
