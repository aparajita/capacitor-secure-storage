// Runs the demo's test suite (demo/src/tests) on one platform and reports
// its results. Usage: node scripts/run-tests.mjs <android|ios|web>
// android first runs the plugin's instrumented tests (android/src/androidTest).
//
// android needs a running emulator, ios a booted simulator, and web an
// installed Chromium-based browser (or its path in CHROME_PATH).

import { execFile, spawn } from 'node:child_process'
import { existsSync } from 'node:fs'
import { mkdtemp, readFile, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import path from 'node:path'
import process from 'node:process'
import { createInterface } from 'node:readline'
import { setTimeout as delay } from 'node:timers/promises'
import { fileURLToPath } from 'node:url'
import { promisify } from 'node:util'

const root = fileURLToPath(new URL('..', import.meta.url))
const demo = path.join(root, 'demo')
const execFileAsync = promisify(execFile)
const protocol = JSON.parse(
  await readFile(path.join(demo, 'src/tests/protocol.json'), 'utf8'),
)

const SUITE_TIMEOUT_MS = 120_000
const INSTRUMENTED_TIMEOUT_MS = 300_000
const MAX_OUTPUT_BYTES = 64 * 1024 * 1024
const WEB_PORT = 4173
const SERVER_POLL_MS = 200
const SERVER_POLL_LIMIT = 50

const ESCAPE = '\u{1B}'
const GREEN = `${ESCAPE}[32m`
const RED = `${ESCAPE}[31m`
const RESET = `${ESCAPE}[0m`

const browsers = [
  process.env.CHROME_PATH,
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  '/Applications/Chromium.app/Contents/MacOS/Chromium',
  '/Applications/Brave Browser.app/Contents/MacOS/Brave Browser',
  '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge',
]

async function run(command, args, options = {}) {
  try {
    const { stdout } = await execFileAsync(command, args, {
      cwd: root,
      maxBuffer: MAX_OUTPUT_BYTES,
      ...options,
    })

    return stdout
  } catch (error) {
    throw new Error(
      `${command} ${args.join(' ')} failed:\n${error.stdout}${error.stderr}`,
      { cause: error },
    )
  }
}

async function buildDemo() {
  await run('pnpm', ['builder'])
  await run('pnpm', ['--filter', 'demo', 'build'], {
    env: { ...process.env, VITE_RUN_TESTS: 'true' },
  })
}

/**
 * Copies the built demo into a native project and returns the app id.
 */
async function sync(platform, configPath) {
  await run('pnpm', ['--filter', 'demo', 'exec', 'cap', 'sync', platform])
  const config = JSON.parse(await readFile(path.join(demo, configPath), 'utf8'))
  return config.appId
}

function printResult(line) {
  const passed = line.startsWith(protocol.pass)
  const color = passed ? GREEN : RED
  console.log(`${color}${line}${RESET}`)
  return passed
}

/**
 * Reads the suite's result lines from a process's output until the suite
 * reports that it is done, then stops the process.
 *
 * `clean` strips what the platform's log adds after the suite's own text.
 */
async function readResults(child, clean = (line) => line) {
  const counts = { passed: 0, failed: 0 }

  try {
    await new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        reject(new Error('The suite did not finish in time'))
      }, SUITE_TIMEOUT_MS)

      const onLine = (rawLine) => {
        const start = rawLine.indexOf(protocol.prefix)

        if (start === -1) {
          return
        }

        const line = clean(rawLine.slice(start + protocol.prefix.length).trim())

        if (line === protocol.done) {
          clearTimeout(timer)
          resolve()
        } else if (printResult(line)) {
          counts.passed += 1
        } else {
          counts.failed += 1
        }
      }

      for (const stream of [child.stdout, child.stderr]) {
        createInterface({ input: stream }).on('line', onLine)
      }

      child.on('error', reject)
    })
  } finally {
    child.kill()
  }

  return counts
}

async function emulatorSerial() {
  const devices = await run('adb', ['devices'])
  const match = /^(emulator-\d+)\tdevice$/mu.exec(devices)

  if (match) {
    return match[1]
  }

  throw new Error('No Android emulator is running')
}

async function android() {
  const serial = await emulatorSerial()
  const appId = await sync(
    'android',
    'android/app/src/main/assets/capacitor.config.json',
  )
  const adb = async (...args) => run('adb', ['-s', serial, ...args])

  await run('./gradlew', ['--quiet', 'connectedDebugAndroidTest'], {
    cwd: path.join(root, 'android'),
    env: { ...process.env, ANDROID_SERIAL: serial },
    // On an emulator that is still locked, the tests never start.
    timeout: INSTRUMENTED_TIMEOUT_MS,
  })
  await run('./gradlew', ['--quiet', 'assembleDebug'], {
    cwd: path.join(demo, 'android'),
  })
  await adb(
    'install',
    '-r',
    path.join(demo, 'android/app/build/outputs/apk/debug/app-debug.apk'),
  )
  await adb('logcat', '-c')

  const log = spawn('adb', [
    '-s',
    serial,
    'logcat',
    'Capacitor/Console:V',
    '*:S',
  ])
  const results = readResults(log)
  await adb('shell', 'am', 'start', '-S', '-n', `${appId}/.MainActivity`)
  return results
}

async function bootedSimulator() {
  const list = JSON.parse(
    await run('xcrun', ['simctl', 'list', 'devices', 'booted', '--json']),
  )
  const [device] = Object.values(list.devices).flat()

  if (device) {
    return device.udid
  }

  throw new Error('No iOS simulator is booted')
}

async function ios() {
  const udid = await bootedSimulator()
  const appId = await sync('ios', 'ios/App/App/capacitor.config.json')
  const derivedData = path.join(demo, 'ios/.derivedData')

  await run(
    'xcodebuild',
    [
      '-quiet',
      '-scheme',
      'App',
      '-destination',
      `id=${udid}`,
      '-derivedDataPath',
      derivedData,
      'build',
    ],
    { cwd: path.join(demo, 'ios/App') },
  )
  await run('xcrun', [
    'simctl',
    'install',
    udid,
    path.join(derivedData, 'Build/Products/Debug-iphonesimulator/App.app'),
  ])

  // A pty makes the app write each console line as it is logged. Through a
  // pipe, its output stays in a buffer until the app exits.
  return readResults(
    spawn('xcrun', [
      'simctl',
      'launch',
      '--console-pty',
      '--terminate-running-process',
      udid,
      appId,
    ]),
  )
}

async function waitForServer(url) {
  for (let attempt = 0; attempt < SERVER_POLL_LIMIT; attempt += 1) {
    try {
      // Each attempt waits for the one before it.

      await fetch(url)
      return
    } catch {
      await delay(SERVER_POLL_MS)
    }
  }

  throw new Error(`The preview server did not start at ${url}`)
}

async function web() {
  const browser = browsers.find(
    (candidate) => candidate && existsSync(candidate),
  )

  if (!browser) {
    throw new Error('No Chromium-based browser found; set CHROME_PATH')
  }

  const url = `http://localhost:${WEB_PORT}/`
  const profile = await mkdtemp(path.join(tmpdir(), 'secure-storage-test-'))
  const server = spawn(
    path.join(demo, 'node_modules/.bin/vite'),
    ['preview', '--port', String(WEB_PORT), '--strictPort'],
    { cwd: demo },
  )

  try {
    await waitForServer(url)

    // Chromium logs a console message as `"<text>", source: <url> (<line>)`.
    return await readResults(
      spawn(browser, [
        '--headless=new',
        '--no-first-run',
        '--enable-logging=stderr',
        '--v=0',
        `--user-data-dir=${profile}`,
        url,
      ]),
      (line) => line.replace(/", source: .*$/u, ''),
    )
  } finally {
    server.kill()
    await rm(profile, { recursive: true, force: true })
  }
}

const platforms = { android, ios, web }
const platform = platforms[process.argv[2]]

if (!platform) {
  console.error(`Usage: run-tests.mjs <${Object.keys(platforms).join('|')}>`)
  process.exit(1)
}

try {
  await buildDemo()
  const { passed, failed } = await platform()
  console.log(`${passed} passed, ${failed} failed`)
  process.exit(passed === 0 || failed > 0 ? 1 : 0)
} catch (error) {
  console.error(error.message)
  process.exit(1)
}
