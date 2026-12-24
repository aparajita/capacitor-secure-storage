import {
  KeychainAccess,
  SecureStorage,
} from '@aparajita/capacitor-secure-storage'

import type { TestCase } from './runner'
import { assertEqual } from './runner'
import { key } from './store'

// whenPasscodeSetThisDeviceOnly is left out: the simulator has no passcode,
// and iOS refuses to store such an item without one.
const accessOptions = [
  KeychainAccess.whenUnlocked,
  KeychainAccess.whenUnlockedThisDeviceOnly,
  KeychainAccess.afterFirstUnlock,
  KeychainAccess.afterFirstUnlockThisDeviceOnly,
]

const accessCases = accessOptions.map((access): TestCase => ({
  name: `get returns an item stored with access ${KeychainAccess[access]}`,
  run: async (): Promise<void> => {
    await SecureStorage.set(key, 'value', true, false, access)
    assertEqual(await SecureStorage.get(key), 'value')
  },
}))

/**
 * Stores key in the iCloud keychain and then in the local one, which leaves
 * an item in each.
 */
async function storeInBothKeychains(): Promise<void> {
  await SecureStorage.set(key, 'synced', true, true)
  await SecureStorage.set(key, 'local', true, false)
}

const iosCases: TestCase[] = [
  ...accessCases,
  {
    name: 'get with sync returns an item stored with sync',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, 'synced', true, true)
      assertEqual(await SecureStorage.get(key, true, true), 'synced')
    },
  },
  {
    name: 'get without sync does not find an item stored with sync',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, 'synced', true, true)
      assertEqual(await SecureStorage.get(key, true, false), null)
    },
  },
  {
    name: 'keys with sync lists once a key held in both keychains',
    run: async (): Promise<void> => {
      await storeInBothKeychains()
      assertEqual(await SecureStorage.keys(true), [key])
    },
  },
  {
    name: 'clear with sync removes a key held in both keychains',
    run: async (): Promise<void> => {
      await storeInBothKeychains()
      await SecureStorage.set('local only', 'value')
      await SecureStorage.clear(true)
      assertEqual(await SecureStorage.keys(true), [])
    },
  },
  {
    name: 'remove with sync removes a key from both keychains',
    run: async (): Promise<void> => {
      await storeInBothKeychains()
      assertEqual(await SecureStorage.remove(key, true), true)
      assertEqual(await SecureStorage.keys(true), [])
    },
  },
]

export default iosCases
