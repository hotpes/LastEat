package com.lasteat.app

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.lasteat.app.ui.customer.CustomerTheme

@Composable
internal fun OwnerEntryFlow(
    selection: OwnerStoreSelectionViewModel,
    certificate: BusinessCertificateViewModel,
    session: OwnerSessionViewModel,
    kakaoConfigured: Boolean,
    onSignIn: () -> Unit,
    onClose: () -> Unit,
) {
    var confirmPlace by rememberSaveable { mutableStateOf(false) }
    var showCertificate by rememberSaveable { mutableStateOf(false) }
    var showLogin by rememberSaveable { mutableStateOf(false) }
    var submitAfterLogin by rememberSaveable { mutableStateOf(false) }
    var showHome by rememberSaveable { mutableStateOf(false) }

    val submit = {
        val store = selection.selected
        val info = certificate.confirmedInfo
        if (store != null && info != null) {
            session.register(OwnerRegistrationDraft(store, info)) {
                showLogin = false
                showHome = true
            }
        }
    }
    LaunchedEffect(session.hasSession, submitAfterLogin) {
        if (session.hasSession && submitAfterLogin) {
            submitAfterLogin = false
            showLogin = false
            submit()
        }
    }
    val back = {
        when {
            showCertificate -> {
                certificate.dismiss()
                showCertificate = false
            }
            showLogin || showHome -> {
                showLogin = false
                showHome = false
                submitAfterLogin = false
            }
            else -> onClose()
        }
    }
    BackHandler { if (!session.isRegistering) back() }

    val access = session.access
    when {
        showHome && access is OwnerAccess.Granted -> OwnerPreviewApp(
            accessToken = access.accessToken,
            onAccessError = session::onOwnerAccessError,
            onClose = back,
            storeId = access.storeId,
        )
        showLogin || showHome -> OwnerLoginScreen(
            access = access,
            kakaoConfigured = kakaoConfigured,
            onSignIn = onSignIn,
            onRetry = session::enterOwner,
            onClose = back,
        )
        else -> OwnerStoreSelectionScreen(
            selection = selection,
            isSubmitting = session.isRegistering,
            submitError = session.registrationError,
            onContinue = { confirmPlace = true },
            onOwnerHome = {
                showHome = true
                session.enterOwner()
            },
            onClose = onClose,
        )
    }

    CustomerTheme {
        if (confirmPlace) {
            val store = selection.selected
            if (store != null) {
                AlertDialog(
                    onDismissRequest = { confirmPlace = false },
                    title = { Text("이 가게를 등록하시겠습니까?") },
                    text = {
                        Text(
                            "${store.storeName}\n${store.place.address}\n\n" +
                                "사업자등록증의 정보를 확인한 뒤 등록을 진행해요.",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmPlace = false
                            showCertificate = true
                        }) { Text("사업자등록증 확인") }
                    },
                    dismissButton = { TextButton(onClick = { confirmPlace = false }) { Text("취소") } },
                )
            }
        }
        if (showCertificate) {
            BusinessCertificateDialog(
                certificate = certificate,
                onClose = { showCertificate = false },
                onConfirmed = {
                    if (session.hasSession) {
                        submit()
                    } else {
                        submitAfterLogin = true
                        showLogin = true
                        session.enterOwner()
                    }
                },
            )
        }
    }
}
