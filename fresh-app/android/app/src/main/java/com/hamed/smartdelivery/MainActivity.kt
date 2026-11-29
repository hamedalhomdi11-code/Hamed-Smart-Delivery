package com.hamed.smartdelivery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hamed.smartdelivery.domain.WorkCommand
import com.hamed.smartdelivery.domain.WorkReducer
import com.hamed.smartdelivery.domain.WorkState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var state by remember { mutableStateOf(WorkState()) }
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("حامد سمارت دليفري", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            when {
                                state.mode.name == "SEARCHING" -> "وضع البحث عن الطلبات"
                                state.hasReceivedOrder -> "تم استلام الطلب — البحث متوقف"
                                else -> "متوقف"
                            },
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                        Button(onClick = {
                            val command = when (state.primaryAction) {
                                com.hamed.smartdelivery.domain.PrimaryAction.START_SEARCH -> WorkCommand.StartSearch
                                com.hamed.smartdelivery.domain.PrimaryAction.ORDER_RECEIVED -> WorkCommand.OrderReceived
                                com.hamed.smartdelivery.domain.PrimaryAction.TASK_COMPLETE -> WorkCommand.TaskCompleted
                            }
                            state = WorkReducer.reduce(state, command)
                        }) {
                            Text(
                                when (state.primaryAction) {
                                    com.hamed.smartdelivery.domain.PrimaryAction.START_SEARCH -> "البحث عن الطلبات"
                                    com.hamed.smartdelivery.domain.PrimaryAction.ORDER_RECEIVED -> "وصلني طلب"
                                    com.hamed.smartdelivery.domain.PrimaryAction.TASK_COMPLETE -> "انتهاء المهمة"
                                }
                            )
                        }
                        if (state.shouldShowEndWork) {
                            Button(
                                modifier = Modifier.padding(top = 12.dp),
                                onClick = { state = WorkReducer.reduce(state, WorkCommand.EndWork) }
                            ) { Text("إنهاء العمل") }
                        }
                    }
                }
            }
        }
    }
}
