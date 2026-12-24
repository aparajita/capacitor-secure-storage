import type { StorageErrorType } from '@aparajita/capacitor-secure-storage'
import { StorageError } from '@aparajita/capacitor-secure-storage'

import protocol from './protocol.json'

export interface TestCase {
  name: string
  run: () => Promise<void>
}

export interface TestResult {
  name: string

  /**
   * Undefined when the case passed.
   */
  failure?: string
}

/**
 * Fails unless the two values have the same JSON form, which is
 * what the store keeps.
 */
export function assertEqual(actual: unknown, expected: unknown): void {
  const actualJson = JSON.stringify(actual)
  const expectedJson = JSON.stringify(expected)

  if (actualJson !== expectedJson) {
    throw new Error(`expected ${expectedJson}, got ${actualJson}`)
  }
}

export async function assertRejects(
  operation: () => Promise<unknown>,
  code: StorageErrorType,
): Promise<void> {
  let result: unknown

  try {
    result = await operation()
  } catch (error) {
    if (error instanceof StorageError && error.code === code) {
      return
    }

    throw new Error(`expected a ${code} StorageError, got ${String(error)}`, {
      cause: error,
    })
  }

  throw new Error(
    `expected a ${code} StorageError, got ${JSON.stringify(result)}`,
  )
}

async function runCase(
  testCase: TestCase,
  beforeEach: () => Promise<void>,
): Promise<TestResult> {
  try {
    await beforeEach()
    await testCase.run()
    return { name: testCase.name }
  } catch (error) {
    return {
      name: testCase.name,
      failure: error instanceof Error ? error.message : String(error),
    }
  }
}

function report(result: TestResult): void {
  const line =
    result.failure === undefined
      ? `${protocol.pass} ${result.name}`
      : `${protocol.fail} ${result.name}: ${result.failure}`

  console.log(`${protocol.prefix} ${line}`)
}

/**
 * Runs the cases in order and writes each result to the console in
 * the form scripts/run-tests.mjs reads, then a final line when all
 * have run.
 */
export async function runSuite(
  cases: TestCase[],
  beforeEach: () => Promise<void>,
  onResult: (result: TestResult) => void,
): Promise<void> {
  for (const testCase of cases) {
    // Cases share one store, so they cannot run concurrently.

    const result = await runCase(testCase, beforeEach)
    report(result)
    onResult(result)
  }

  console.log(`${protocol.prefix} ${protocol.done}`)
}
