package com.amurcanov.tgwsproxy

internal class NetworkProfileChangeDetector(
    initialProfile: NetworkProfile? = null,
    initialNetworkHandle: Long? = null,
    initialReachable: Boolean = initialProfile?.type != NetworkProfileType.UNKNOWN,
) {
    private var previous = initialProfile
    private var previousNetworkHandle = initialNetworkHandle
    private var wasReachable = initialReachable && initialProfile != null

    fun shouldNotify(
        newProfile: NetworkProfile,
        networkHandle: Long? = null,
        reachable: Boolean = newProfile.type != NetworkProfileType.UNKNOWN,
    ): Boolean {
        val old = previous
        val oldHandle = previousNetworkHandle
        val recovered = reachable && !wasReachable
        previous = newProfile
        previousNetworkHandle = networkHandle
        wasReachable = reachable
        return old != null && reachable && (
            recovered || oldHandle != networkHandle || old.id != newProfile.id || old.type != newProfile.type
        )
    }
}
