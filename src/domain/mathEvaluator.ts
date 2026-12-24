export function evaluateMathExpression(expr: string): number {
  const s = expr
    .replace(/\s+/g, '')
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/,/g, '.');
  if (!s) throw new Error("Ifoda bo'sh");

  let pos = 0;

  const eat = (ch: string): boolean => {
    if (s[pos] === ch) {
      pos++;
      return true;
    }
    return false;
  };

  const parseExpression = (): number => {
    let x = parseTerm();
    while (pos < s.length) {
      if (eat('+')) x += parseTerm();
      else if (eat('-')) x -= parseTerm();
      else break;
    }
    return x;
  };

  const parseTerm = (): number => {
    let x = parsePower();
    while (pos < s.length) {
      if (eat('*')) x *= parsePower();
      else if (eat('/')) {
        const d = parsePower();
        if (d === 0) throw new Error("0 ga bo'lish mumkin emas");
        x /= d;
      } else if (eat('%')) {
        x %= parsePower();
      } else break;
    }
    return x;
  };

  const parsePower = (): number => {
    const x = parseUnary();
    if (eat('^')) return Math.pow(x, parsePower());
    return x;
  };

  const parseUnary = (): number => {
    if (eat('+')) return parseUnary();
    if (eat('-')) return -parseUnary();
    return parsePrimary();
  };

  const parsePrimary = (): number => {
    if (eat('(')) {
      const x = parseExpression();
      if (!eat(')')) throw new Error("Qavs yopilmagan: ')' kutilgan");
      return x;
    }
    if (s.slice(pos, pos + 2).toLowerCase() === 'pi') {
      pos += 2;
      return Math.PI;
    }
    if (s[pos] === 'e' && !/[a-zA-Z0-9.]/.test(s[pos + 1] ?? '')) {
      pos++;
      return Math.E;
    }
    const fnMatch = s.slice(pos).match(/^(sqrt|abs|sin|cos|tan|ln|log|round|floor|ceil)\(/i);
    if (fnMatch) {
      const fn = fnMatch[1].toLowerCase();
      pos += fn.length + 1;
      const arg = parseExpression();
      if (!eat(')')) throw new Error(`${fn}() qavsi yopilmagan`);
      switch (fn) {
        case 'sqrt':
          if (arg < 0) throw new Error("Manfiy sondan ildiz yo'q");
          return Math.sqrt(arg);
        case 'abs':
          return Math.abs(arg);
        case 'sin':
          return Math.sin((arg * Math.PI) / 180);
        case 'cos':
          return Math.cos((arg * Math.PI) / 180);
        case 'tan':
          return Math.tan((arg * Math.PI) / 180);
        case 'ln':
          return Math.log(arg);
        case 'log':
          return Math.log10(arg);
        case 'round':
          return Math.round(arg);
        case 'floor':
          return Math.floor(arg);
        case 'ceil':
          return Math.ceil(arg);
      }
    }
    const numMatch = s.slice(pos).match(/^\d+(\.\d+)?/);
    if (numMatch) {
      pos += numMatch[0].length;
      return Number(numMatch[0]);
    }
    throw new Error(`Kutilmagan belgi: '${s[pos] ?? 'EOF'}'`);
  };

  const result = parseExpression();
  if (pos < s.length) {
    throw new Error(`Ortib qolgan belgi: '${s.slice(pos)}'`);
  }
  return result;
}
