import type { DataType } from '@aparajita/capacitor-secure-storage'
import {
  SecureStorage,
  StorageErrorType,
} from '@aparajita/capacitor-secure-storage'

import type { TestCase } from './runner'
import { assertEqual, assertRejects } from './runner'
import { key } from './store'

const longStringLength = 10_000
const date = new Date('2024-02-29T12:34:56.789Z')

const values: [string, DataType][] = [
  ['a string', 'hello'],
  ['an empty string', ''],
  ['a string beyond ASCII', 'héllo 🌍 שלום'],
  ['a long string', 'x'.repeat(longStringLength)],
  ['a number', 42.5],
  ['zero', 0],
  ['false', false],
  ['an object', { name: 'value', list: ['x', null], nested: { on: true } }],
  ['an array', [1, 'two', { three: 3 }]],
]

const roundTripCases = values.map(([name, value]): TestCase => ({
  name: `get returns ${name} stored by set`,
  run: async (): Promise<void> => {
    await SecureStorage.set(key, value)
    assertEqual(await SecureStorage.get(key), value)
  },
}))

const emptyKeyOperations: [string, () => Promise<unknown>][] = [
  ['get', async (): Promise<unknown> => SecureStorage.get('')],
  ['set', async (): Promise<unknown> => SecureStorage.set('', 'value')],
  ['setItem', async (): Promise<unknown> => SecureStorage.setItem('', 'value')],
  ['remove', async (): Promise<unknown> => SecureStorage.remove('')],
  ['removeItem', async (): Promise<unknown> => SecureStorage.removeItem('')],
]

const emptyKeyCases = emptyKeyOperations.map(([name, operation]): TestCase => ({
  name: `${name} rejects an empty key`,
  run: async (): Promise<void> =>
    assertRejects(operation, StorageErrorType.missingKey),
}))

const dataCases: TestCase[] = [
  ...roundTripCases,
  {
    name: 'get returns a Date stored by set',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, date)
      const stored = await SecureStorage.get(key)
      assertEqual(stored instanceof Date, true)
      assertEqual(stored, date)
    },
  },
  {
    name: 'get returns the ISO string of a Date when convertDate is false',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, date)
      const stored = await SecureStorage.get(key, false)
      assertEqual(typeof stored, 'string')
      assertEqual(stored, date.toISOString())
    },
  },
  {
    name: 'set replaces the value under a key',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, 'first')
      await SecureStorage.set(key, 'second')
      assertEqual(await SecureStorage.get(key), 'second')
    },
  },
  {
    name: 'get returns null for a key that was never set',
    run: async (): Promise<void> => {
      assertEqual(await SecureStorage.get(key), null)
    },
  },
  {
    name: 'getItem returns null for a key that was never set',
    run: async (): Promise<void> => {
      assertEqual(await SecureStorage.getItem(key), null)
    },
  },
  {
    name: 'getItem returns null for an empty key',
    run: async (): Promise<void> => {
      assertEqual(await SecureStorage.getItem(''), null)
    },
  },
  {
    name: 'getItem returns the string stored by setItem',
    run: async (): Promise<void> => {
      await SecureStorage.setItem(key, 'not JSON')
      assertEqual(await SecureStorage.getItem(key), 'not JSON')
    },
  },
  {
    name: 'getItem returns the JSON text of a value stored by set',
    run: async (): Promise<void> => {
      await SecureStorage.set(key, { name: 'value' })
      assertEqual(await SecureStorage.getItem(key), '{"name":"value"}')
    },
  },
  {
    name: 'get rejects a stored string that is not JSON',
    run: async (): Promise<void> => {
      await SecureStorage.setItem(key, 'not JSON')
      await assertRejects(
        async (): Promise<unknown> => SecureStorage.get(key),
        StorageErrorType.invalidData,
      )
    },
  },
  ...emptyKeyCases,
]

export default dataCases
