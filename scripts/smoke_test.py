#!/usr/bin/env python3
"""Integration smoke test; requires docker compose stack to be running. No pip packages."""
import json
import urllib.request
import urllib.error

ROOT = 'http://localhost:8080'

def call(method, url, payload=None):
    data = None if payload is None else json.dumps(payload).encode()
    request = urllib.request.Request(url, data=data, method=method,
                                     headers={'Content-Type': 'application/json'})
    with urllib.request.urlopen(request, timeout=15) as response:
        return json.load(response)

def start(scenario):
    return call('POST', ROOT + '/sagas', {'agent': 'A100', 'amount': 2000, 'scenario': scenario})

for scenario, expected in [('SUCCESS', 'COMPLETED'),
                           ('PAYMENT_FAIL', 'COMPENSATED'),
                           ('TICKET_FAIL', 'COMPENSATED'),
                           ('TICKET_TIMEOUT', 'TICKET_UNKNOWN')]:
    result = start(scenario)
    assert result['status'] == expected, (scenario, result)
    ident = result['bookingId']
    assert call('GET', ROOT + '/sagas/' + ident)['status'] == expected
    print(f'OK {scenario}: {expected} ({ident})')
    if scenario == 'TICKET_TIMEOUT':
        call('POST', f'http://localhost:8083/tickets/{ident}/resolve?status=NOT_ISSUED')
        resolved = call('POST', ROOT + '/sagas/' + ident + '/reconcile')
        assert resolved['status'] == 'COMPENSATED', resolved
        print('OK TIMEOUT -> NOT_ISSUED -> compensation')
print('All demo scenarios passed')
