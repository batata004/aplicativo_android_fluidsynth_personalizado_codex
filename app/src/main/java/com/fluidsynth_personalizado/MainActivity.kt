package com.fluidsynth_personalizado

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Estado.iniciar(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface(Modifier.fillMaxSize()) { Tela() } } }
    }
}

@Composable
fun Tela() {
    val seletor = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> uris.forEach { Estado.importar(it) } }
    LaunchedEffect(Unit) { while (true) { Estado.atualizarCc(); delay(100) } }
    LazyColumn(Modifier.statusBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("FluidSynth Personalizado", style = MaterialTheme.typography.headlineSmall)
                Button(onClick = { seletor.launch(arrayOf("*/*")) }) { Text("Importar SoundFont") }
                if (Estado.ocupado.value) LinearProgressIndicator(Modifier.fillMaxWidth())
                Estado.fontes.forEach { fonte ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fonte, Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = { Estado.removerFonte(fonte) }) { Text("Remover") }
                    }
                }
                Text(if (Estado.conectado.value) "🟢 App MIDI conectado — recebendo comandos" else "Porta MIDI IN ativa — aguardando conexão")
                Text("VOLUME: %.2f".format(Estado.ganho.value))
                Slider(Estado.ganho.value, { Estado.definirGanho(it) }, valueRange = 0f..1f)
            }
        }
        item { CartaoDesempenho() }
        item { CartaoReverb() }
        itemsIndexed(Estado.canais) { i, c -> CartaoCanal(i, c) }
    }
}

@Composable
fun CartaoDesempenho() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Desempenho / latência", style = MaterialTheme.typography.titleSmall)
            Text("Polifonia: ${Estado.polifonia.value} vozes")
            Slider(Estado.polifonia.value.toFloat(), { Estado.definirPolifonia(it.toInt().coerceIn(16, 1024)) }, valueRange = 16f..1024f)
            val metodos = listOf(0, 1, 4, 7, 5, 6)
            val nomes = listOf("Desligada (mais leve)", "Linear (rápida)", "4ª ordem", "7ª ordem", "Sinc médio", "Sinc alto")
            Text("Interpolação: " + nomes[metodos.indexOf(Estado.interpolacao.value).coerceAtLeast(0)])
            var menu by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { menu = true }) { Text("Escolher interpolação") }
                DropdownMenu(menu, { menu = false }) {
                    nomes.forEachIndexed { idx, label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; Estado.definirInterpolacao(metodos[idx]) })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chorus", Modifier.weight(1f))
                Switch(Estado.chorusLigado.value, { Estado.definirChorus(it) })
            }
            Text("Buffer de áudio: ${Estado.multiplicadorBuffer.value} × bloco do dispositivo")
            Slider(Estado.multiplicadorBuffer.value.toFloat(), { Estado.definirBuffer(it.toInt().coerceIn(1, 4)) }, valueRange = 1f..4f, steps = 2)
            Text("Buffer menor reduz latência e pode causar falhas de áudio. Polifonia, interpolação e buffer aplicam na hora.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun CartaoCanal(i: Int, c: CfgCanal) {
    var menuPreset by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Canal ${i + 1}" + (if (i == 9) " (percussão GM)" else "") + ": V. ${Estado.ccVolume[i]} / R ${Estado.ccReverb[i]}", style = MaterialTheme.typography.titleSmall)
            Box {
                OutlinedButton(onClick = { menuPreset = true }) {
                    Text(if (c.nome.isEmpty()) "Escolher instrumento" else "%03d:%03d  %s".format(c.banco, c.prog, c.nome), maxLines = 1)
                }
                DropdownMenu(menuPreset, { menuPreset = false }, modifier = Modifier.heightIn(max = 480.dp)) {
                    Estado.fontes.forEach { fonte ->
                        DropdownMenuItem(text = { Text(fonte, style = MaterialTheme.typography.titleSmall) }, onClick = { }, enabled = false)
                        Estado.presets[fonte].orEmpty().forEach { p ->
                            DropdownMenuItem(
                                text = { Text("%03d:%03d  %s".format(p.banco, p.prog, p.nome), maxLines = 1) },
                                onClick = { menuPreset = false; Estado.escolher(i, fonte, p) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CartaoReverb() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Reverb global (todos os canais)", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(Estado.reverbLigado.value, { Estado.reverbLigado.value = it; Estado.aplicarReverb() })
            }
            Ajuste("Tamanho da sala", Estado.reverbSala, 0f..1.2f)
            Ajuste("Amortecimento", Estado.reverbAmort, 0f..1f)
            Ajuste("Largura estéreo", Estado.reverbLarg, 0f..100f, 1)
            Ajuste("Nível do reverb", Estado.reverbNivel, 0f..1f)
            Ajuste("Envio por canal (CC 91)", Estado.reverbEnvio, 0f..127f, 0)
            TextButton(onClick = { Estado.reverbPadrao() }) { Text("Restaurar padrão") }
        }
    }
}

@Composable
fun Ajuste(nome: String, estado: androidx.compose.runtime.MutableState<Float>, faixa: ClosedFloatingPointRange<Float>, casas: Int = 2) {
    Text("$nome: " + "%.${casas}f".format(estado.value))
    Slider(estado.value, { estado.value = it; Estado.aplicarReverb() }, valueRange = faixa, enabled = Estado.reverbLigado.value)
}
