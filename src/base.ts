/* eslint-disable @typescript-eslint/require-await */
import { Capacitor, CapacitorException, WebPlugin } from '@capacitor/core'

import type { DataType, SecureStoragePlugin } from './definitions.js'
import {
  KeychainAccess,
  StorageError,
  StorageErrorType,
} from './definitions.js'

function isStorageErrorType(
  value: string | undefined,
): value is keyof typeof StorageErrorType {
  return value !== undefined && Object.keys(StorageErrorType).includes(value)
}

// oxlint-disable eslint/class-methods-use-this -- Protected methods don't use `this` but need to be overridden
export abstract class SecureStorageBase
  extends WebPlugin
  implements SecureStoragePlugin
{
  protected static missingKey(): never {
    throw new StorageError('No key provided', StorageErrorType.missingKey)
  }

  protected prefix = 'capacitor-storage_'
  protected sync = false
  protected access = KeychainAccess.whenUnlocked

  async setSynchronize(sync: boolean): Promise<void> {
    this.sync = sync

    if (Capacitor.getPlatform() === 'ios') {
      return this.setSynchronizeKeychain({ sync })
    }

    // no-op on other platforms
  }

  async getSynchronize(): Promise<boolean> {
    return this.sync
  }

  // @native

  protected abstract setSynchronizeKeychain(options: {
    sync: boolean
  }): Promise<void>

  async setDefaultKeychainAccess(access: KeychainAccess): Promise<void> {
    this.access = access
  }

  protected async tryOperation<T>(operation: () => Promise<T>): Promise<T> {
    try {
      return await operation()
    } catch (error) {
      // Native calls which reject will throw a CapacitorException with a code.
      // We want to convert these to StorageErrors.
      if (
        error instanceof CapacitorException &&
        isStorageErrorType(error.code)
      ) {
        throw new StorageError(error.message, error.code)
      }

      throw error
    }
  }

  async get(
    key: string,
    convertDate = true,
    sync?: boolean,
  ): Promise<DataType | null> {
    if (key) {
      const { data } = await this.tryOperation(async () =>
        this.internalGetItem({
          prefixedKey: this.prefixedKey(key),
          sync: sync ?? this.sync,
        }),
      )

      if (data === null) {
        return null
      }

      if (convertDate) {
        const date = parseISODate(data)

        if (date) {
          return date
        }
      }

      try {
        // eslint-disable-next-line @typescript-eslint/no-unsafe-type-assertion
        return JSON.parse(data) as DataType
      } catch {
        throw new StorageError('Invalid data', StorageErrorType.invalidData)
      }
    }

    return SecureStorageBase.missingKey()
  }

  async getItem(key: string): Promise<string | null> {
    if (key) {
      const { data } = await this.tryOperation(async () =>
        this.internalGetItem({
          prefixedKey: this.prefixedKey(key),
          sync: this.sync,
        }),
      )

      return data
    }

    return null
  }

  // @native
  protected abstract internalGetItem(options: {
    prefixedKey: string
    sync: boolean
  }): Promise<{ data: string | null }>

  async set(
    key: string,
    data: DataType,
    convertDate = true,
    sync?: boolean,
    access?: KeychainAccess,
  ): Promise<void> {
    if (key) {
      let convertedData = data

      if (convertDate && data instanceof Date) {
        convertedData = data.toISOString()
      }

      return this.tryOperation(async () =>
        this.internalSetItem({
          prefixedKey: this.prefixedKey(key),
          data: JSON.stringify(convertedData),
          sync: sync ?? this.sync,
          access: access ?? this.access,
        }),
      )
    }

    return SecureStorageBase.missingKey()
  }

  async setItem(key: string, value: string): Promise<void> {
    if (key) {
      return this.tryOperation(async () =>
        this.internalSetItem({
          prefixedKey: this.prefixedKey(key),
          data: value,
          sync: this.sync,
          access: this.access,
        }),
      )
    }

    return SecureStorageBase.missingKey()
  }

  // @native
  protected abstract internalSetItem(options: {
    prefixedKey: string
    data: string
    sync: boolean
    access: KeychainAccess
  }): Promise<void>

  async remove(key: string, sync?: boolean): Promise<boolean> {
    if (key) {
      const { success } = await this.tryOperation(async () =>
        this.internalRemoveItem({
          prefixedKey: this.prefixedKey(key),
          sync: sync ?? this.sync,
        }),
      )

      return success
    }

    return SecureStorageBase.missingKey()
  }

  async removeItem(key: string): Promise<void> {
    if (key) {
      await this.tryOperation(async () =>
        this.internalRemoveItem({
          prefixedKey: this.prefixedKey(key),
          sync: this.sync,
        }),
      )

      return
    }

    SecureStorageBase.missingKey()
  }

  // @native
  protected abstract internalRemoveItem(options: {
    prefixedKey: string
    sync: boolean
  }): Promise<{ success: boolean }>

  abstract clear(sync?: boolean): Promise<void>

  async clearItemsWithPrefix(options: {
    prefix: string
    sync: boolean
  }): Promise<void> {
    const prefix = this.checkPrefix(options.prefix)

    await this.tryOperation(async () =>
      this.internalClearItemsWithPrefix({
        prefix,
        sync: options.sync,
      }),
    )
  }

  // @native
  protected abstract internalClearItemsWithPrefix(options: {
    prefix: string
    sync: boolean
  }): Promise<void>

  checkPrefix(prefix: string): string {
    if (prefix.trim().length === 0) {
      throw new StorageError(
        'Blank prefix provided',
        StorageErrorType.missingPrefix,
      )
    }

    return prefix
  }

  async keys(sync?: boolean): Promise<string[]> {
    const { keys } = await this.tryOperation(async () =>
      this.internalGetPrefixedKeys({
        prefix: this.prefix,
        sync: sync ?? this.sync,
      }),
    )

    const prefixLength = this.prefix.length
    return keys.map((key) => key.slice(prefixLength))
  }

  // @native
  protected abstract internalGetPrefixedKeys(options: {
    prefix: string
    sync: boolean
  }): Promise<{ keys: string[] }>

  async getKeyPrefix(): Promise<string> {
    return this.prefix
  }

  async setKeyPrefix(prefix: string): Promise<void> {
    this.prefix = this.checkPrefix(prefix)
  }

  protected prefixedKey(key: string): string {
    return this.prefix + key
  }
}

// RegExp to match an ISO 8601 date string in the form YYYY-MM-DDTHH:mm:ss.sssZ
const isoDateRE =
  /^"(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2}).(\d{3})Z"$/u

function parseISODate(isoDate: string): Date | null {
  const match = isoDateRE.exec(isoDate)

  if (match) {
    const year = Number(match[1])
    const month = Number(match[2]) - 1 // month is zero-based
    const day = Number(match[3])
    const hour = Number(match[4])
    const minute = Number(match[5])
    const second = Number(match[6])
    const millis = Number(match[7])
    const epochTime = Date.UTC(year, month, day, hour, minute, second, millis)
    return new Date(epochTime)
  }

  return null
}
/* eslint-enable @typescript-eslint/require-await */
