package com.heartpressed.simplehelptech.protocol

object SHPC {
    const val ok = 1
    const val license = -3
    const val okPasswordChange = 3
    const val totpTokenRequest = 170
    const val totpTokenSet = 171
    const val waitForAuthorisation = 190
    const val notifyListChanged = 10001000
    const val notifyCustomerLiveChanged = 10003000
    const val notifyMachineAdded = 10007000
    const val notifyMachineOnline = 10008000
    const val notifyMachineOffline = 10009000
    const val notifyMachineRemoved = 10010000
    const val notifyMachineRemovedByID = 10010001
    const val notifyMachineFilterableChanged = 10011000
    const val notifyMachineDataChanged = 10012000
    const val notifySGUpdating = 10024000
    const val notifyRemoteUserAccept = 10025000
    const val notifyBatch = 10026010
}

object SHMsg {
    const val mtWrap = -1524849380
    const val getMachineList = 13000
    const val getCustomerList = 12000
    const val getCustomerSessionsList = 14000
    const val connectTo = 2000
    const val connectToMachine = 8000
    const val kill = 5000

    const val socketFirst = -4517462
    const val socketFirstMachinePassword = -572662307
    const val socketBadPassword = 1126292666
    const val socketPasswordOK = -1412623820

    const val key = 65536
    const val mouseMove = 131073
    const val mouseDown = 131074
    const val mouseUp = 131075
    const val mouseWheel = 131076

    const val screenGrab = 196609
    const val screenSizePacket = 196613
    const val screenPacketBatch = 196617
    const val screenContinuous = 196624
    const val screenForceResendAll = 196627
    const val screenPacketAsPNG = 196631

    const val clipGetState = 262162
    const val clipPutState = 262163
    const val clipPutStateAndPaste = 262164
    const val clipState = 262165

    const val asyncCommand = 524288
    const val requestElevationAndRun = 65558
    const val commandGetMachineInfo = -1061158878
    const val commandReboot = -1061158879
    const val commandDoControlAltDelete = -1061158876
    const val error = -286392320
    const val errorElevationRequired = -421134336
    const val commandSessionInfo = -791674879
    const val commandTerminateSession = 202113158
    const val commandRunToolboxItem = -1061158811
    const val commandRunToolboxItemStatus = -1061158810
    const val waylandCaptureWarning = 196658

    const val terminalCommand = 655362
    const val terminalOutput = 655363
    const val terminalWinSize = 655364
    const val terminalNew = 655369

    const val buttonLeft = 1024
    const val buttonMiddle = 2048
    const val buttonRight = 4096

    const val charUndefined = 65535
    const val vkUndefined = 0
}

object SHPlane {
    const val techServer = 0
    const val techNotify = 1
    const val userConnect = 2
}

object SHAuthStatus {
    const val loggedOut = 0
    const val loggedIn = 1
    const val mfaPending = 2
    const val passwordResetRequired = 4
}

object SHMFAType {
    const val emailRequired = 100
    const val emailResend = 110
    const val appRequired = 120
    const val appResend = 130
    const val appSetupRequired = 140
    const val mfaSwitch = 141
    const val challengeRequired = 150
}

object SHModifier {
    const val shift = 1
    const val ctrl = 2
    const val meta = 4
    const val alt = 8
}

object SHCookie {
    const val sessionName = "shelp-tc-sessionid"
}
