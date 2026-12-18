export default class AiGatewayProvider {
  id() {
    return 'ai-gateway';
  }

  async callApi(prompt, context) {
    const url = process.env.GATEWAY_URL || 'http://localhost:8080/v1/chat/completions';
    const vars = context?.vars || {};
    const body = {
      model: vars.model || 'gemini-2.5-flash',
      messages: [{ role: 'user', content: prompt }],
      response_format: { type: vars.responseFormatType || 'text' },
    };

    const res = await fetch(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-API-Key': vars.apiKey || 'dev-engineer-key',
      },
      body: JSON.stringify(body),
    });

    const text = await res.text();
    let parsed;
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = text;
    }

    return {
      output: JSON.stringify({ status: res.status, body: parsed }),
    };
  }
}
