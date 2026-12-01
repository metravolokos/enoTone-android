package app.enotone.android

/**
 * Shared fake [AccountSettingsGateway] for [AccountSettingsViewModel] tests. Lives in its own
 * file so the split login and sign-out suites keep one source of truth for the fake's behaviour.
 */
internal class FakeAccountSettingsGateway : AccountSettingsGateway {
    var persisted: StoredWebDavLogin? = null
    var accepted = false
    var saves = 0
    var verifyCalls = 0
    var tracks = 12
    var exitCalls = 0
    var failExit = false
    var pending = false
    var recoverPending = false
    var recoverCalls = 0
    var restoreFails = false
    var reauthentication = false
    var verificationResult: AccountVerificationResult? = null
    var provider = CloudProvider.DEFAULT
    var failSetProvider = false

    /** Ordered side effects: proves the provider marker is written before the vault. */
    val events = mutableListOf<String>()

    /** Endpoint captured from the endpoint-aware save/verifyOutcome overloads (ADR-0106). */
    var savedEndpoint: SourceEndpoint? = null
    var verifiedEndpoint: SourceEndpoint? = null

    override suspend fun restore(): StoredWebDavLogin? =
        if (restoreFails) error("Invalid credential envelope") else persisted

    override suspend fun sourceProvider(): CloudProvider = provider

    override suspend fun setSourceProvider(provider: CloudProvider) {
        if (failSetProvider) error("Unable to persist source provider")
        events += "setSourceProvider:${provider.name}"
        this.provider = provider
    }

    override suspend fun signOutPending(): Boolean = pending

    override suspend fun recoverPendingSignOut(): Boolean {
        recoverCalls++
        if (!recoverPending) return false
        pending = false
        return true
    }

    override suspend fun reauthenticationRequired(): Boolean = reauthentication

    override suspend fun markReauthenticationRequired() {
        reauthentication = true
    }

    override suspend fun verify(email: String, password: String): Boolean {
        verifyCalls++
        return accepted
    }

    override suspend fun verifyOutcome(email: String, password: String): AccountVerificationResult =
        verificationResult ?: if (verify(email, password)) AccountVerificationResult.ACCEPTED
        else AccountVerificationResult.CLOUD_UNAVAILABLE

    override suspend fun verifyOutcome(
        email: String,
        password: String,
        endpoint: SourceEndpoint,
    ): AccountVerificationResult {
        verifiedEndpoint = endpoint
        return verifyOutcome(email, password)
    }

    override suspend fun save(email: String, password: String) {
        saves++
        events += "save"
        persisted = StoredWebDavLogin(email, password)
        reauthentication = false
    }

    override suspend fun save(email: String, password: String, endpoint: SourceEndpoint) {
        saves++
        events += "save"
        savedEndpoint = endpoint
        persisted = StoredWebDavLogin(email, password, endpoint)
        reauthentication = false
    }

    override suspend fun countTracks(email: String) = tracks

    override suspend fun signOut(email: String) {
        exitCalls++
        if (failExit) throw AccountSignOutFailure(AccountSignOutFailure.Step.TRACKS)
        persisted = null
    }
}
