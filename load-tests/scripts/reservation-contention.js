import { check, sleep } from 'k6'
import exec from 'k6/execution'
import http from 'k6/http'
import { Counter, Trend } from 'k6/metrics'

const baseUrl = (__ENV.BASE_URL || 'http://api:8080').replace(/\/$/, '')
const userCount = Number.parseInt(__ENV.USER_COUNT || '1000', 10)
const password = 'load-test-password-123'
const batchSize = 10
const expectedReservationStatuses = http.expectedStatuses(201, 409)

if (userCount !== 1000) {
  throw new Error('This contention test requires exactly 1000 users')
}

const totalCreated = new Counter('reservations_created')
const totalConflicts = new Counter('reservation_conflicts')
const totalUnexpected = new Counter('reservation_unexpected_responses')

const events = {
  capacity_3: {
    id: '00000000-0000-0000-0000-000000000001',
    label: 'capacidade 3',
    raceOffsetMs: 8_000,
    created: new Counter('event_capacity_3_created'),
    conflicts: new Counter('event_capacity_3_conflicts'),
    unexpected: new Counter('event_capacity_3_unexpected'),
    duration: new Trend('event_capacity_3_duration', true),
  },
  capacity_50: {
    id: '00000000-0000-0000-0000-000000000002',
    label: 'capacidade 50',
    raceOffsetMs: 38_000,
    created: new Counter('event_capacity_50_created'),
    conflicts: new Counter('event_capacity_50_conflicts'),
    unexpected: new Counter('event_capacity_50_unexpected'),
    duration: new Trend('event_capacity_50_duration', true),
  },
  capacity_1: {
    id: '00000000-0000-0000-0000-000000000003',
    label: 'capacidade 1',
    raceOffsetMs: 68_000,
    created: new Counter('event_capacity_1_created'),
    conflicts: new Counter('event_capacity_1_conflicts'),
    unexpected: new Counter('event_capacity_1_unexpected'),
    duration: new Trend('event_capacity_1_duration', true),
  },
}

export const options = {
  setupTimeout: '15m',
  teardownTimeout: '10s',
  batch: batchSize,
  batchPerHost: batchSize,
  summaryTrendStats: ['min', 'avg', 'med', 'p(90)', 'p(95)', 'max'],
  scenarios: {
    event_capacity_3: {
      executor: 'per-vu-iterations',
      exec: 'reserveCapacityThree',
      vus: userCount,
      iterations: 1,
      maxDuration: '29s',
      gracefulStop: '1s',
    },
    event_capacity_50: {
      executor: 'per-vu-iterations',
      exec: 'reserveCapacityFifty',
      vus: userCount,
      iterations: 1,
      startTime: '30s',
      maxDuration: '29s',
      gracefulStop: '1s',
    },
    event_capacity_1: {
      executor: 'per-vu-iterations',
      exec: 'reserveCapacityOne',
      vus: userCount,
      iterations: 1,
      startTime: '60s',
      maxDuration: '29s',
      gracefulStop: '1s',
    },
  },
  thresholds: {
    'checks{phase:reservation}': ['rate==1'],
    'http_req_failed{phase:reservation}': ['rate==0'],
    event_capacity_3_created: ['count==3'],
    event_capacity_3_conflicts: ['count==997'],
    event_capacity_3_unexpected: ['count==0'],
    event_capacity_50_created: ['count==50'],
    event_capacity_50_conflicts: ['count==950'],
    event_capacity_50_unexpected: ['count==0'],
    event_capacity_1_created: ['count==1'],
    event_capacity_1_conflicts: ['count==999'],
    event_capacity_1_unexpected: ['count==0'],
    reservations_created: ['count==54'],
    reservation_conflicts: ['count==2946'],
    reservation_unexpected_responses: ['count==0'],
  },
}

function userEmail(index) {
  return `loadtest-${String(index + 1).padStart(4, '0')}@example.test`
}

function clientIp(index) {
  return `10.77.${Math.floor(index / 254)}.${(index % 254) + 1}`
}

function jsonParams(index, tags) {
  return {
    headers: {
      'Content-Type': 'application/json',
      'X-Forwarded-For': clientIp(index),
    },
    tags,
    timeout: '20s',
  }
}

function abortSetup(message) {
  exec.test.abort(`Load-test setup failed: ${message}`)
}

function waitForApi() {
  for (let attempt = 0; attempt < 60; attempt += 1) {
    const response = http.get(`${baseUrl}/api/v1/health`, {
      tags: { phase: 'setup', operation: 'health' },
      timeout: '3s',
    })
    if (response.status === 200) {
      return
    }
    sleep(1)
  }
  abortSetup('API health endpoint did not become ready')
}

function registerUsers() {
  for (let start = 0; start < userCount; start += batchSize) {
    const requests = []
    for (let index = start; index < Math.min(start + batchSize, userCount); index += 1) {
      requests.push({
        method: 'POST',
        url: `${baseUrl}/api/v1/auth/register`,
        body: JSON.stringify({
          name: `Participante de Carga ${String(index + 1).padStart(3, '0')}`,
          email: userEmail(index),
          password,
        }),
        params: jsonParams(index, { phase: 'setup', operation: 'register' }),
      })
    }

    const responses = http.batch(requests)
    if (responses.some((response) => response.status !== 201)) {
      abortSetup(`registration batch ${start / batchSize + 1} returned an unexpected status`)
    }
  }
}

function loginUsers() {
  const tokens = new Array(userCount)

  for (let start = 0; start < userCount; start += batchSize) {
    const requests = []
    for (let index = start; index < Math.min(start + batchSize, userCount); index += 1) {
      requests.push({
        method: 'POST',
        url: `${baseUrl}/api/v1/auth/login`,
        body: JSON.stringify({
          email: userEmail(index),
          password,
        }),
        params: jsonParams(index, { phase: 'setup', operation: 'login' }),
      })
    }

    const responses = http.batch(requests)
    responses.forEach((response, offset) => {
      if (response.status !== 200) {
        abortSetup(`login batch ${start / batchSize + 1} returned an unexpected status`)
      }

      const token = response.json('accessToken')
      if (typeof token !== 'string' || token.length === 0) {
        abortSetup(`login batch ${start / batchSize + 1} returned an invalid token`)
      }
      tokens[start + offset] = token
    })
  }

  return tokens
}

export function setup() {
  waitForApi()
  registerUsers()
  const tokens = loginUsers()

  return {
    tokens,
    raceBaseEpochMs: Date.now(),
  }
}

function waitForRace(raceEpochMs) {
  const remainingMs = raceEpochMs - Date.now()
  if (remainingMs > 0) {
    sleep(remainingMs / 1000)
  }
}

function reserve(eventKey, data) {
  const event = events[eventKey]
  const userIndex = exec.scenario.iterationInTest
  const token = data.tokens[userIndex]

  if (typeof token !== 'string') {
    exec.test.abort(`No token available for user index ${userIndex}`)
  }

  waitForRace(data.raceBaseEpochMs + event.raceOffsetMs)

  const response = http.post(
    `${baseUrl}/api/v1/events/${event.id}/reservations`,
    null,
    {
      headers: {
        Authorization: `Bearer ${token}`,
        'X-Forwarded-For': clientIp(userIndex),
      },
      tags: {
        phase: 'reservation',
        event: eventKey,
        operation: 'create_reservation',
        name: `POST reservation - ${event.label}`,
      },
      timeout: '20s',
      responseCallback: expectedReservationStatuses,
    },
  )

  const created = response.status === 201
  const conflict = response.status === 409
  const unexpected = !created && !conflict

  event.created.add(created ? 1 : 0)
  event.conflicts.add(conflict ? 1 : 0)
  event.unexpected.add(unexpected ? 1 : 0)
  event.duration.add(response.timings.duration)
  totalCreated.add(created ? 1 : 0)
  totalConflicts.add(conflict ? 1 : 0)
  totalUnexpected.add(unexpected ? 1 : 0)

  check(
    response,
    {
      'reservation returned 201 or 409': () => created || conflict,
      'created reservation is confirmed': (result) =>
        !created || result.json('status') === 'CONFIRMED',
    },
    { phase: 'reservation', event: eventKey },
  )
}

export function reserveCapacityThree(data) {
  reserve('capacity_3', data)
}

export function reserveCapacityFifty(data) {
  reserve('capacity_50', data)
}

export function reserveCapacityOne(data) {
  reserve('capacity_1', data)
}

function metricValue(data, name, value, fallback = 0) {
  return data.metrics[name]?.values?.[value] ?? fallback
}

function formatDuration(data, metricName) {
  const values = data.metrics[metricName]?.values || {}
  return [
    `min=${(values.min ?? 0).toFixed(2)}ms`,
    `avg=${(values.avg ?? 0).toFixed(2)}ms`,
    `med=${(values.med ?? 0).toFixed(2)}ms`,
    `p90=${(values['p(90)'] ?? 0).toFixed(2)}ms`,
    `p95=${(values['p(95)'] ?? 0).toFixed(2)}ms`,
    `max=${(values.max ?? 0).toFixed(2)}ms`,
  ].join(' ')
}

function failedThresholds(data) {
  const failures = []
  Object.entries(data.metrics).forEach(([metricName, metric]) => {
    Object.entries(metric.thresholds || {}).forEach(([threshold, result]) => {
      if (!result.ok) {
        failures.push(`${metricName}: ${threshold}`)
      }
    })
  })
  return failures
}

export function handleSummary(data) {
  const failures = failedThresholds(data)
  const lines = [
    '',
    'RESUMO DO TESTE DE CONCORRÊNCIA',
    `Resultado dos thresholds: ${failures.length === 0 ? 'APROVADO' : 'REPROVADO'}`,
    `Duração total: ${(data.state.testRunDurationMs / 1000).toFixed(2)}s`,
    `Requisições HTTP: ${metricValue(data, 'http_reqs', 'count')}`,
    `Taxa média: ${metricValue(data, 'http_reqs', 'rate').toFixed(2)} req/s`,
    '',
    `Capacidade 3: 201=${metricValue(data, 'event_capacity_3_created', 'count')} 409=${metricValue(data, 'event_capacity_3_conflicts', 'count')} inesperadas=${metricValue(data, 'event_capacity_3_unexpected', 'count')}`,
    `Latência: ${formatDuration(data, 'event_capacity_3_duration')}`,
    '',
    `Capacidade 50: 201=${metricValue(data, 'event_capacity_50_created', 'count')} 409=${metricValue(data, 'event_capacity_50_conflicts', 'count')} inesperadas=${metricValue(data, 'event_capacity_50_unexpected', 'count')}`,
    `Latência: ${formatDuration(data, 'event_capacity_50_duration')}`,
    '',
    `Capacidade 1: 201=${metricValue(data, 'event_capacity_1_created', 'count')} 409=${metricValue(data, 'event_capacity_1_conflicts', 'count')} inesperadas=${metricValue(data, 'event_capacity_1_unexpected', 'count')}`,
    `Latência: ${formatDuration(data, 'event_capacity_1_duration')}`,
  ]

  if (failures.length > 0) {
    lines.push('', 'Thresholds que falharam:', ...failures.map((failure) => `- ${failure}`))
  }

  lines.push('', 'O relatório completo foi salvo em load-tests/results/k6-summary.json.', '')

  return {
    stdout: lines.join('\n'),
    '/results/k6-summary.json': JSON.stringify(data, null, 2),
  }
}
