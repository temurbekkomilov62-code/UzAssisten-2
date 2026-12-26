import test from 'node:test';
import assert from 'node:assert/strict';
import {
  CONNECTOR_CATALOG,
  filterConnectors,
  validateMcpServerInput,
} from './connectors';

test('filterConnectors narrows by category and search query', () => {
  assert.equal(filterConnectors('ALL', '').length, CONNECTOR_CATALOG.length);
  const dev = filterConnectors('DEVELOPER', 'github');
  assert.equal(dev.length, 1);
  assert.equal(dev[0]?.id, 'github');
});

test('validateMcpServerInput enforces https or localhost URLs', () => {
  const bad = validateMcpServerInput('MyMCP', 'http://evil.example.com/sse');
  assert.equal(bad.ok, false);

  const emptyName = validateMcpServerInput('   ', 'https://mcp.uz/sse');
  assert.equal(emptyName.ok, false);

  const good = validateMcpServerInput('GitHub MCP', 'https://api.githubcopilot.com/mcp/', 0, 'tok');
  assert.equal(good.ok, true);
  if (good.ok) {
    assert.equal(good.server.name, 'GitHub MCP');
    assert.equal(good.server.enabled, true);
  }
});
