import dataCases from './data-cases'
import iosCases from './ios-cases'
import keyCases from './key-cases'
import type { TestCase } from './runner'
import { isIOS } from './store'

const suite: TestCase[] = [
  ...dataCases,
  ...keyCases,
  ...(isIOS ? iosCases : []),
]

export default suite
