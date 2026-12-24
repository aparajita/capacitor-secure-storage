import { SecureStorage } from '@aparajita/capacitor-secure-storage'
import { Capacitor } from '@capacitor/core'

export const testPrefix = 'secure-storage-test_'
export const otherPrefix = 'secure-storage-test-other_'
export const key = 'key'
export const isIOS = Capacitor.getPlatform() === 'ios'
export const isAndroid = Capacitor.getPlatform() === 'android'

async function clearPrefix(prefix: string): Promise<void> {
  await SecureStorage.setKeyPrefix(prefix)

  // With sync on, iOS clears both the local and the iCloud keychain.
  await SecureStorage.clear(isIOS)
}

/**
 * Leaves the store empty under both test prefixes, with the test prefix
 * current and sync off. Items under any other prefix are not touched.
 */
export async function resetStore(): Promise<void> {
  await SecureStorage.setSynchronize(false)
  await clearPrefix(otherPrefix)
  await clearPrefix(testPrefix)
}
