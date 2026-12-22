export function evaluateMath(expr: string): number {
  const clean = expr
    .trim()
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/\^/g, '**')
    .replace(/π/g, 'pi');

  if (!clean) throw new Error("Bo'sh ifoda");

  const tokens = tokenize(clean);
  let pos = 0;

  function peek(): string | undefined {
    return tokens[pos];
  }
  function consume(): string {
    return tokens[pos++];
  }

  function parseExpression(): number {
    let left = parseTerm();
    while (peek() === '+' || peek() === '-') {
      const op = consume();
      const right = parseTerm();
      left = op === '+' ? left + right : left - right;
    }
    return left;
  }

  function parseTerm(): number {
    let left = parsePower();
    while (peek() === '*' || peek() === '/' || peek() === '%') {
      const op = consume();
      const right = parsePower();
      if (op === '*') left *= right;
      else if (op === '/') {
        if (right === 0) throw new Error("Nolga bo'lib bo'lmaydi");
        left /= right;
      } else {
        left %= right;
      }
    }
    return left;
  }

  function parsePower(): number {
    const base = parseUnary();
    if (peek() === '**') {
      consume();
      return Math.pow(base, parsePower());
    }
    return base;
  }

  function parseUnary(): number {
    if (peek() === '-') {
      consume();
      return -parseUnary();
    }
    if (peek() === '+') {
      consume();
      return parseUnary();
    }
    return parsePrimary();
  }

  function parsePrimary(): number {
    const tok = peek();
    if (!tok) throw new Error('Kutilmagan yakun');
    if (tok === '(') {
      consume();
      const val = parseExpression();
      if (consume() !== ')') throw new Error("Yopuvchi ')' yo'q");
      return val;
    }
    if (/^[a-zA-Z_]+$/.test(tok)) {
      const name = consume().toLowerCase();
      if (name === 'pi') return Math.PI;
      if (name === 'e') return Math.E;
      if (peek() === '(') {
        consume();
        const arg = parseExpression();
        if (consume() !== ')') throw new Error("Funksiya ')' yo'q");
        switch (name) {
          case 'sqrt': return Math.sqrt(arg);
          case 'abs': return Math.abs(arg);
          case 'sin': return Math.sin(arg);
          case 'cos': return Math.cos(arg);
          case 'tan': return Math.tan(arg);
          case 'log':
          case 'log10': return Math.log10(arg);
          case 'ln': return Math.log(arg);
          case 'round': return Math.round(arg);
          case 'floor': return Math.floor(arg);
          case 'ceil': return Math.ceil(arg);
          default: throw new Error(`Noma'lum funksiya: ${name}`);
        }
      }
      throw new Error(`Noma'lum o'zgaruvchi: ${name}`);
    }
    const num = Number(consume());
    if (Number.isNaN(num)) throw new Error(`Noto'g'ri son: ${tok}`);
    return num;
  }

  const res = parseExpression();
  if (pos < tokens.length) throw new Error(`Ortib qolgan belgi: ${tokens[pos]}`);
  return res;
}

function tokenize(input: string): string[] {
  const out: string[] = [];
  let i = 0;
  while (i < input.length) {
    const ch = input[i];
    if (/\s/.test(ch)) {
      i++;
      continue;
    }
    if (ch === '*' && input[i + 1] === '*') {
      out.push('**');
      i += 2;
      continue;
    }
    if ('+-*/%()'.includes(ch)) {
      out.push(ch);
      i++;
      continue;
    }
    if (/[0-9.]/.test(ch)) {
      let num = '';
      while (i < input.length && /[0-9.]/.test(input[i])) {
        num += input[i++];
      }
      out.push(num);
      continue;
    }
    if (/[a-zA-Z_]/.test(ch)) {
      let ident = '';
      while (i < input.length && /[a-zA-Z0-9_]/.test(input[i])) {
        ident += input[i++];
      }
      out.push(ident);
      continue;
    }
    throw new Error(`Noto'g'ri belgi: ${ch}`);
  }
  return out;
}

export function formatMathResult(value: number): string {
  if (!Number.isFinite(value)) return String(value);
  if (Math.abs(value - Math.round(value)) < 1e-10) return String(Math.round(value));
  return Number(value.toFixed(8)).toString();
}
