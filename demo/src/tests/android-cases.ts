import { SecureStorage } from '@aparajita/capacitor-secure-storage'
import { registerPlugin } from '@capacitor/core'

import type { TestCase } from './runner'
import { assertEqual } from './runner'
import { key } from './store'

interface LegacyItemsPlugin {
  write: (options: { name: string; data: string }) => Promise<void>
}

// Implemented by LegacyItemsPlugin.java in the demo's Android project.
const legacyItems = registerPlugin<LegacyItemsPlugin>('LegacyItems')

// resetStore() does not clear this prefix.
const legacyPrefix = 'secure-storage-test-legacy_'
const legacyData = 'stored by an earlier version'

/**
 * Stores an item the way earlier versions of the plugin did. The plugin
 * moves such items on the first SecureStorage call the app makes after it
 * starts, so this has to finish before that call.
 */
export async function writeLegacyItem(): Promise<void> {
  await legacyItems.write({ name: `${legacyPrefix}${key}`, data: legacyData })
}

const androidCases: TestCase[] = [
  {
    name: 'an item stored by an earlier version is found after an upgrade',
    run: async (): Promise<void> => {
      await SecureStorage.setKeyPrefix(legacyPrefix)
      assertEqual(await SecureStorage.keys(), [key])
      assertEqual(await SecureStorage.getItem(key), legacyData)
      await SecureStorage.clear()
    },
  },
]

export default androidCases
