import {
  SecureStorage,
  StorageErrorType,
} from '@aparajita/capacitor-secure-storage'

import type { TestCase } from './runner'
import { assertEqual, assertRejects } from './runner'
import { key, otherPrefix, testPrefix } from './store'

async function sortedKeys(): Promise<string[]> {
  const keys = await SecureStorage.keys()
  // toSorted() is newer than the oldest WebView the demo supports.
  // eslint-disable-next-line unicorn/no-array-sort
  return keys.sort((a, b) => a.localeCompare(b))
}

const keyCases: TestCase[] = [
  {
    name: 'remove returns true and deletes an item that exists',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, 'value')
      assertEqual(await SecureStorage.remove(key), true)
      assertEqual(await SecureStorage.get(key), null)
    },
  },
  {
    name: 'remove returns false for a key that was never set',
    run: async (): Promise<void> => {
      assertEqual(await SecureStorage.remove(key), false)
    },
  },
  {
    name: 'removeItem deletes an item',
    run: async (): Promise<void> => {
      await SecureStorage.setItem(key, 'value')
      await SecureStorage.removeItem(key)
      assertEqual(await SecureStorage.getItem(key), null)
    },
  },
  {
    name: 'keys returns each stored key without the prefix',
    run: async (): Promise<void> => {
      await SecureStorage.set('a', 1)
      await SecureStorage.set('b', 2)
      assertEqual(await sortedKeys(), ['a', 'b'])
    },
  },
  {
    name: 'keys omits a removed key',
    run: async (): Promise<void> => {
      await SecureStorage.set('a', 1)
      await SecureStorage.set('b', 2)
      await SecureStorage.remove('a')
      assertEqual(await sortedKeys(), ['b'])
    },
  },
  {
    name: 'keys and clear leave items under another prefix alone',
    run: async (): Promise<void> => {
      await SecureStorage.setKeyPrefix(otherPrefix)
      await SecureStorage.set('theirs', 'kept')
      await SecureStorage.setKeyPrefix(testPrefix)
      await SecureStorage.set('mine', 'cleared')
      assertEqual(await sortedKeys(), ['mine'])

      await SecureStorage.clear()
      assertEqual(await sortedKeys(), [])

      await SecureStorage.setKeyPrefix(otherPrefix)
      assertEqual(await SecureStorage.get('theirs'), 'kept')
    },
  },
  {
    name: 'an item is not found under another prefix',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, 'value')
      await SecureStorage.setKeyPrefix(otherPrefix)
      assertEqual(await SecureStorage.get(key), null)
    },
  },
  {
    name: 'setKeyPrefix rejects a blank prefix and keeps the current one',
    run: async (): Promise<void> => {
      await assertRejects(
        async (): Promise<unknown> => SecureStorage.setKeyPrefix('  '),
        StorageErrorType.missingPrefix,
      )
      assertEqual(await SecureStorage.getKeyPrefix(), testPrefix)
    },
  },
  {
    name: 'getSynchronize returns the value given to setSynchronize',
    run: async (): Promise<void> => {
      await SecureStorage.setSynchronize(true)
      assertEqual(await SecureStorage.getSynchronize(), true)
      await SecureStorage.setSynchronize(false)
      assertEqual(await SecureStorage.getSynchronize(), false)
    },
  },
]

export default keyCases
