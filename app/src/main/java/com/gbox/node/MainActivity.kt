package com.gbox.node

import android.app.Activity
import android.app.ActivityManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private val bg = Color.rgb(8, 8, 12)
    private val panel = Color.rgb(22, 18, 31)
    private val purple = Color.rgb(176, 38, 255)

    private lateinit var status: TextView
    private lateinit var modeInfo: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 24)
        }

        scroll.addView(page)

        page.addView(label("GBOX", 32f, purple, true))
        page.addView(label("NODE", 18f, Color.WHITE, true))

        status = label(
            "● Protótipo iniciado",
            16f,
            Color.GREEN,
            true
        )

        page.addView(card(status))

        page.addView(label("DISPOSITIVO", 20f, Color.WHITE, true))

        page.addView(card(label(
            "Fabricante: ${Build.MANUFACTURER}\n" +
            "Modelo: ${Build.MODEL}\n" +
            "Android: ${Build.VERSION.RELEASE}\n" +
            "Arquitetura: ${Build.SUPPORTED_ABIS.firstOrNull()}",
            14f,
            Color.LTGRAY,
            false
        )))

        page.addView(label("MEMÓRIA RAM", 20f, Color.WHITE, true))

        page.addView(card(label(
            memoryText(),
            14f,
            Color.LTGRAY,
            false
        )))

        page.addView(label("MODO DE OPERAÇÃO", 20f, Color.WHITE, true))

        modeInfo = label(
            "Modo atual: Normal",
            16f,
            Color.WHITE,
            true
        )

        page.addView(card(modeInfo))

        page.addView(modeButton("Normal") {
            setMode("Normal")
        })

        page.addView(modeButton("Modo Node") {
            setMode("Node (teste local)")
        })

        page.addView(modeButton("Pausado") {
            setMode("Pausado")
        })

        page.addView(card(label(
            "GBOX Node 0.1.0\n\n" +
            "Esta versão é um protótipo local. " +
            "Ainda não conecta ao GBOX Controller " +
            "nem executa tarefas distribuídas.",
            13f,
            Color.LTGRAY,
            false
        )))

        setContentView(scroll)
    }

    private fun setMode(value: String) {
        modeInfo.text = "Modo atual: $value"

        status.text = when (value) {
            "Pausado" -> "● Tarefas pausadas"
            "Node (teste local)" -> "● Modo Node selecionado"
            else -> "● Protótipo iniciado"
        }
    }

    private fun memoryText(): String {
        val manager =
            getSystemService(ACTIVITY_SERVICE) as ActivityManager

        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)

        val total = info.totalMem / (1024 * 1024)
        val available = info.availMem / (1024 * 1024)

        return "RAM total: ${total} MB\n" +
            "RAM disponível: ${available} MB\n" +
            "RAM em uso aproximada: ${total - available} MB"
    }

    private fun modeButton(
        text: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(65, 28, 94))

            setOnClickListener {
                action()
            }

            layoutParams = LinearLayout.LayoutParams(
                -1,
                52
            )
        }
    }

    private fun label(
        text: String,
        size: Float,
        color: Int,
        bold: Boolean
    ): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)

            if (bold) {
                setTypeface(
                    typeface,
                    android.graphics.Typeface.BOLD
                )
            }

            setPadding(8, 8, 8, 8)
        }
    }

    private fun card(child: View): LinearLayout {
        return LinearLayout(this).apply {
            setBackgroundColor(panel)
            setPadding(14, 12, 14, 12)
            addView(child)

            layoutParams = LinearLayout.LayoutParams(
                -1,
                -2
            )
        }
    }
}
