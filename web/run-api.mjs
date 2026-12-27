import { spawn } from 'node:child_process'

// Windows needs .\mvnw.cmd, other systems need ./mvnw.
const maven = process.platform === 'win32' ? '.\\mvnw.cmd' : './mvnw'
const root = new URL('..', import.meta.url)

spawn(`${maven} spring-boot:run`, { cwd: root, shell: true, stdio: 'inherit' }).on('exit', (code) =>
  process.exit(code ?? 1),
)
