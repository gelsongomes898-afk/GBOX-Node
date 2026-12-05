package com.gbox.node

import android.app.Activity
import android.app.ActivityManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val bg = Color.rgb(8, 8, 12)
    private val panel = Color.rgb(22, 18, 31)
    private val inputBg = Color.rgb(14, 12, 20)
    private val purple = Color.rgb(176, 38, 255)
    private val buttonPurple = Color.rgb(65, 28, 94)
    private val primaryButtonPurple = Color.rgb(122, 26, 184)
    private val dangerButtonBg = Color.rgb(92, 24, 42)

    private lateinit var storage: NodeStorage
    private lateinit var apiClient: GboxApiClient
    private lateinit var deviceId: String

    private val networkExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var connectionState: ConnectionState = ConnectionState.DESCONECTADO
    private var isRequestInProgress: Boolean = false
    private var lastHeartbeatText: String = "Nenhum heartbeat enviado ainda"
    private var feedbackText: String = "Conexão manual: toque em + ADICIONAR AO GBOX quando quiser conectar."

    private lateinit var status: TextView
    private lateinit var connectionDetails: TextView
    private lateinit var feedbackView: TextView
    private lateinit var ramInfoView: TextView
    private lateinit var modeInfo: TextView

    private lateinit var keyInput: EditText
    private lateinit var addButton: Button
    private lateinit var pauseButton: Button
    private lateinit var resumeButton: Button
    private lateinit var disconnectButton: Button
    private lateinit var resetLocalButton: Button

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (connectionState == ConnectionState.CONECTADO && !isRequestInProgress) {
                sendHeartbeatTick()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        storage = NodeStorage(applicationContext)
        apiClient = GboxApiClient(applicationContext)
        deviceId = storage.getOrCreateDeviceId()

        // Conexão sempre manual ao abrir o app (não cadastra nem conecta automaticamente)
        connectionState = if (storage.getSavedConnectionState() == ConnectionState.PAUSADO && storage.isRegistered()) {
            ConnectionState.PAUSADO
        } else {
            ConnectionState.DESCONECTADO
        }

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(24))
        }
        scroll.addView(page)

        page.addView(label("GBOX", 32f, purple, true))
        page.addView(label("NODE", 18f, Color.WHITE, true))

        status = label("● Desconectado", 16f, Color.LTGRAY, true)
        page.addView(card(status))
        page.addView(spacer(10))

        // Seção de Conexão GBOX Cloud
        page.addView(label("CONEXÃO GBOX CLOUD", 20f, Color.WHITE, true))

        connectionDetails = label("", 14f, Color.LTGRAY, false)
        page.addView(card(connectionDetails))
        page.addView(spacer(8))

        keyInput = EditText(this).apply {
            hint = "Digite a chave do dispositivo (key)"
            setText(storage.getNodeKey())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setBackgroundColor(inputBg)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        page.addView(card(keyInput))
        page.addView(spacer(8))

        feedbackView = label(feedbackText, 13f, Color.rgb(210, 190, 235), false)
        page.addView(card(feedbackView))
        page.addView(spacer(10))

        addButton = largePrimaryButton("+ ADICIONAR AO GBOX") {
            onAddOrConnectClicked()
        }
        page.addView(addButton)
        page.addView(spacer(8))

        pauseButton = modeButton("Pausar Node") {
            pauseNode()
        }
        page.addView(pauseButton)
        page.addView(spacer(8))

        resumeButton = modeButton("Retomar Node") {
            resumeNode()
        }
        page.addView(resumeButton)
        page.addView(spacer(8))

        disconnectButton = actionButton("Desconectar", dangerButtonBg) {
            disconnectNode()
        }
        page.addView(disconnectButton)
        page.addView(spacer(8))

        resetLocalButton = actionButton("Trocar chave / Limpar cadastro local", Color.rgb(40, 35, 52)) {
            resetLocalRegistration()
        }
        page.addView(resetLocalButton)
        page.addView(spacer(14))

        // Seção original: Dispositivo
        page.addView(label("DISPOSITIVO", 20f, Color.WHITE, true))
        page.addView(
            card(
                label(
                    "Fabricante: ${Build.MANUFACTURER}\n" +
                        "Modelo: ${Build.MODEL}\n" +
                        "Android: ${Build.VERSION.RELEASE}\n" +
                        "Arquitetura: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "Desconhecida"}",
                    14f,
                    Color.LTGRAY,
                    false
                )
            )
        )
        page.addView(spacer(10))

        // Seção original: Memória RAM
        page.addView(label("MEMÓRIA RAM", 20f, Color.WHITE, true))
        ramInfoView = label(memoryText(), 14f, Color.LTGRAY, false)
        page.addView(card(ramInfoView))
        page.addView(spacer(10))

        // Seção original: Modo de Operação
        page.addView(label("MODO DE OPERAÇÃO", 20f, Color.WHITE, true))
        modeInfo = label("Modo atual: Normal", 16f, Color.WHITE, true)
        page.addView(card(modeInfo))
        page.addView(spacer(6))

        page.addView(modeButton("Normal") {
            setMode("Normal")
        })
        page.addView(spacer(6))

        page.addView(modeButton("Modo Node") {
            setMode("Node (teste local)")
        })
        page.addView(spacer(6))

        page.addView(modeButton("Pausado") {
            setMode("Pausado")
        })
        page.addView(spacer(12))

        page.addView(
            card(
                label(
                    "GBOX Node 0.1.0\n\n" +
                        "Cadastro manual e monitoramento de heartbeat conectados ao GBOX Cloud. " +
                        "Ainda não executa tarefas distribuídas em segundo plano.",
                    13f,
                    Color.LTGRAY,
                    false
                )
            )
        )

        setContentView(scroll)

        if (storage.isRegistered()) {
            feedbackText = if (connectionState == ConnectionState.PAUSADO) {
                "Dispositivo já cadastrado localmente e pausado. Toque em Retomar Node para enviar heartbeats."
            } else {
                "Dispositivo já cadastrado localmente. Toque em + ADICIONAR AO GBOX para conectar manualmente."
            }
        }

        refreshUi()
    }

    private fun onAddOrConnectClicked() {
        if (isRequestInProgress) return

        val key = keyInput.text.toString().trim()
        if (key.isEmpty()) {
            feedbackText = "Informe a chave de ativação (key) antes de conectar ao GBOX."
            refreshUi()
            return
        }

        storage.saveNodeKey(key)

        // Se já está cadastrado localmente com esta chave, não cadastra de novo: apenas conecta via heartbeat
        if (storage.isRegistered()) {
            connectWithHeartbeat(key, "Reconectando ao GBOX Cloud...")
            return
        }

        isRequestInProgress = true
        feedbackText = "Ativando chave e cadastrando dispositivo no GBOX Cloud..."
        refreshUi()

        val manufacturer = Build.MANUFACTURER ?: ""
        val model = Build.MODEL ?: ""
        val androidVersion = Build.VERSION.RELEASE ?: ""
        val architecture = Build.SUPPORTED_ABIS.firstOrNull() ?: ""

        networkExecutor.execute {
            if (!storage.isKeyActivated()) {
                when (val activateResult = apiClient.activateKey(key, deviceId)) {
                    is ApiResult.Error -> {
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            isRequestInProgress = false
                            feedbackText = activateResult.message
                            refreshUi()
                        }
                        return@execute
                    }
                    is ApiResult.Success -> {
                        storage.setKeyActivated(true)
                    }
                }
            }

            when (val registerResult = apiClient.registerNode(
                key = key,
                deviceId = deviceId,
                manufacturer = manufacturer,
                model = model,
                androidVersion = androidVersion,
                architecture = architecture
            )) {
                is ApiResult.Success -> {
                    storage.setRegistered(true)
                    storage.saveConnectionState(ConnectionState.CONECTADO)

                    // Envia o primeiro heartbeat para confirmar presença online
                    val hbResult = apiClient.sendHeartbeat(key, deviceId)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        isRequestInProgress = false
                        connectionState = ConnectionState.CONECTADO
                        if (hbResult is ApiResult.Success) {
                            lastHeartbeatText = "Último heartbeat: ${currentTimeText()}"
                            feedbackText = "Dispositivo cadastrado e conectado ao GBOX Cloud."
                        } else if (hbResult is ApiResult.Error) {
                            feedbackText = "Cadastrado com sucesso, mas o heartbeat inicial falhou: ${hbResult.message}"
                        }
                        scheduleNextHeartbeat()
                        refreshUi()
                    }
                }
                is ApiResult.Error -> {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        isRequestInProgress = false
                        feedbackText = registerResult.message
                        refreshUi()
                    }
                }
            }
        }
    }

    private fun connectWithHeartbeat(key: String, loadingMessage: String) {
        isRequestInProgress = true
        feedbackText = loadingMessage
        refreshUi()

        networkExecutor.execute {
            when (val result = apiClient.sendHeartbeat(key, deviceId)) {
                is ApiResult.Success -> {
                    storage.saveConnectionState(ConnectionState.CONECTADO)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        isRequestInProgress = false
                        connectionState = ConnectionState.CONECTADO
                        lastHeartbeatText = "Último heartbeat: ${currentTimeText()}"
                        feedbackText = "Conectado ao GBOX Cloud."
                        scheduleNextHeartbeat()
                        refreshUi()
                    }
                }
                is ApiResult.Error -> {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        isRequestInProgress = false
                        feedbackText = result.message
                        if (result.isAuthError) {
                            connectionState = ConnectionState.DESCONECTADO
                            storage.saveConnectionState(ConnectionState.DESCONECTADO)
                        }
                        refreshUi()
                    }
                }
            }
        }
    }

    private fun sendHeartbeatTick() {
        val key = storage.getNodeKey()
        if (key.isBlank() || !storage.isRegistered()) {
            stopHeartbeatLoop()
            connectionState = ConnectionState.DESCONECTADO
            storage.saveConnectionState(ConnectionState.DESCONECTADO)
            refreshUi()
            return
        }

        networkExecutor.execute {
            val result = apiClient.sendHeartbeat(key, deviceId)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (connectionState != ConnectionState.CONECTADO) return@runOnUiThread

                when (result) {
                    is ApiResult.Success -> {
                        lastHeartbeatText = "Último heartbeat: ${currentTimeText()}"
                        feedbackText = "Heartbeat enviado com sucesso."
                        scheduleNextHeartbeat()
                    }
                    is ApiResult.Error -> {
                        feedbackText = "Falha no heartbeat: ${result.message}"
                        if (result.isAuthError) {
                            stopHeartbeatLoop()
                            connectionState = ConnectionState.DESCONECTADO
                            storage.saveConnectionState(ConnectionState.DESCONECTADO)
                        } else {
                            scheduleNextHeartbeat()
                        }
                    }
                }
                refreshUi()
            }
        }
    }

    private fun pauseNode() {
        stopHeartbeatLoop()
        connectionState = ConnectionState.PAUSADO
        storage.saveConnectionState(ConnectionState.PAUSADO)
        modeInfo.text = "Modo atual: Pausado"
        feedbackText = "Node pausado. O envio periódico de heartbeats foi interrompido."
        refreshUi()
    }

    private fun resumeNode() {
        if (!storage.isRegistered()) {
            feedbackText = "Cadastre o dispositivo primeiro tocando em + ADICIONAR AO GBOX."
            refreshUi()
            return
        }
        val key = storage.getNodeKey()
        if (key.isBlank()) {
            feedbackText = "Chave ausente. Limpe o cadastro local e informe uma chave válida."
            refreshUi()
            return
        }
        modeInfo.text = "Modo atual: Node (conectado)"
        connectWithHeartbeat(key, "Retomando Node e enviando heartbeat...")
    }

    private fun disconnectNode() {
        stopHeartbeatLoop()
        connectionState = ConnectionState.DESCONECTADO
        storage.saveConnectionState(ConnectionState.DESCONECTADO)
        modeInfo.text = "Modo atual: Normal"
        feedbackText = "Desconectado do GBOX Cloud. Cadastro salvo localmente para reconexão manual."
        refreshUi()
    }

    private fun resetLocalRegistration() {
        stopHeartbeatLoop()
        storage.clearRegistration()
        connectionState = ConnectionState.DESCONECTADO
        keyInput.setText("")
        lastHeartbeatText = "Nenhum heartbeat enviado ainda"
        feedbackText = "Cadastro local limpo. Informe uma chave e toque em + ADICIONAR AO GBOX."
        refreshUi()
    }

    private fun scheduleNextHeartbeat() {
        stopHeartbeatLoop()
        if (connectionState == ConnectionState.CONECTADO) {
            mainHandler.postDelayed(heartbeatRunnable, GboxConfig.HEARTBEAT_INTERVAL_MS)
        }
    }

    private fun stopHeartbeatLoop() {
        mainHandler.removeCallbacks(heartbeatRunnable)
    }

    private fun setMode(value: String) {
        modeInfo.text = "Modo atual: $value"
        if (value == "Pausado" && connectionState == ConnectionState.CONECTADO) {
            pauseNode()
        } else {
            refreshUi()
        }
    }

    private fun refreshUi() {
        val registered = storage.isRegistered()
        val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "Desconhecida"

        status.text = when (connectionState) {
            ConnectionState.CONECTADO -> "● ${connectionState.label}"
            ConnectionState.PAUSADO -> "● ${connectionState.label}"
            ConnectionState.DESCONECTADO -> "● ${connectionState.label}"
        }
        status.setTextColor(
            when (connectionState) {
                ConnectionState.CONECTADO -> Color.GREEN
                ConnectionState.PAUSADO -> Color.rgb(255, 193, 7)
                ConnectionState.DESCONECTADO -> Color.rgb(230, 120, 120)
            }
        )

        connectionDetails.text =
            "Estado da conexão: ${connectionState.label}\n" +
            "Cadastro local: ${if (registered) "Salvo" else "Não cadastrado"}\n" +
            "Device ID: $deviceId\n" +
            "Modelo: ${Build.MODEL}\n" +
            "Android: ${Build.VERSION.RELEASE}\n" +
            "Arquitetura: $arch\n" +
            "RAM: ${shortRamSummary()}\n" +
            lastHeartbeatText

        ramInfoView.text = memoryText()
        feedbackView.text = feedbackText

        keyInput.isEnabled = !registered && !isRequestInProgress

        addButton.isEnabled = !isRequestInProgress && connectionState == ConnectionState.DESCONECTADO
        addButton.alpha = if (addButton.isEnabled) 1.0f else 0.45f

        pauseButton.isEnabled = !isRequestInProgress && connectionState == ConnectionState.CONECTADO
        pauseButton.alpha = if (pauseButton.isEnabled) 1.0f else 0.45f

        resumeButton.isEnabled = !isRequestInProgress && registered && connectionState == ConnectionState.PAUSADO
        resumeButton.alpha = if (resumeButton.isEnabled) 1.0f else 0.45f

        disconnectButton.isEnabled = !isRequestInProgress && connectionState != ConnectionState.DESCONECTADO
        disconnectButton.alpha = if (disconnectButton.isEnabled) 1.0f else 0.45f

        resetLocalButton.visibility = if (registered && connectionState == ConnectionState.DESCONECTADO) {
            View.VISIBLE
        } else {
            View.GONE
        }
        resetLocalButton.isEnabled = !isRequestInProgress
    }

    private fun memoryText(): String {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)

        val total = info.totalMem / (1024 * 1024)
        val available = info.availMem / (1024 * 1024)

        return "RAM total: $total MB\n" +
            "RAM disponível: $available MB\n" +
            "RAM em uso aproximada: ${total - available} MB"
    }

    private fun shortRamSummary(): String {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        val total = info.totalMem / (1024 * 1024)
        val available = info.availMem / (1024 * 1024)
        return "$available MB livres / $total MB"
    }

    private fun currentTimeText(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    private fun largePrimaryButton(text: String, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setBackgroundColor(primaryButtonPurple)
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-1, dp(60))
        }
    }

    private fun modeButton(text: String, action: () -> Unit): Button {
        return actionButton(text, buttonPurple, action)
    }

    private fun actionButton(text: String, bgColor: Int, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(bgColor)
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) {
                setTypeface(typeface, Typeface.BOLD)
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
    }

    private fun card(child: View): LinearLayout {
        return LinearLayout(this).apply {
            setBackgroundColor(panel)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            addView(child)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
    }

    private fun spacer(dpHeight: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(dpHeight))
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        stopHeartbeatLoop()
        networkExecutor.shutdownNow()
        super.onDestroy()
    }
}
