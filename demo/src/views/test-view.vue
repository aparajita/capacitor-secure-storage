<script setup lang="ts">
import { SplashScreen } from '@capacitor/splash-screen'
import {
  IonContent,
  IonHeader,
  IonItem,
  IonLabel,
  IonList,
  IonPage,
  IonTitle,
  IonToolbar,
} from '@ionic/vue'
import { onMounted, ref } from 'vue'

import type { TestResult } from '../tests/runner'
import { runSuite } from '../tests/runner'
import { resetStore } from '../tests/store'
import suite, { prepareSuite } from '../tests/suite'

const results = ref<TestResult[]>([])
const finished = ref(false)

onMounted(async () => {
  void SplashScreen.hide()

  await prepareSuite()
  await runSuite(suite, resetStore, (result) => {
    results.value.push(result)
  })

  await resetStore()
  finished.value = true
})
</script>

<template>
  <ion-page>
    <ion-header>
      <ion-toolbar>
        <ion-title>
          {{ finished ? 'Tests finished' : 'Running tests…' }}
        </ion-title>
      </ion-toolbar>
    </ion-header>

    <ion-content>
      <ion-list>
        <ion-item
          v-for="result in results"
          :key="result.name"
        >
          <ion-label
            class="ion-text-wrap"
            :color="result.failure === undefined ? 'success' : 'danger'"
          >
            {{ result.name }}
            <p v-if="result.failure !== undefined">{{ result.failure }}</p>
          </ion-label>
        </ion-item>
      </ion-list>
    </ion-content>
  </ion-page>
</template>
