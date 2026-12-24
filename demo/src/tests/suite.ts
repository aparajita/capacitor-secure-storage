import androidCases, { writeLegacyItem } from './android-cases'
import dataCases from './data-cases'
import iosCases from './ios-cases'
import keyCases from './key-cases'
import type { TestCase } from './runner'
import { isAndroid, isIOS } from './store'

const suite: TestCase[] = [
  ...dataCases,
  ...keyCases,
  ...(isIOS ? iosCases : []),
  ...(isAndroid ? androidCases : []),
]

/**
 * Must finish before the app's first SecureStorage call.
 */
export async function prepareSuite(): Promise<void> {
  if (isAndroid) {
    await writeLegacyItem()
  }
}

export default suite
