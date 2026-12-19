module.exports = async function handler(req, res) {
  if (!process.env.DATABASE_URL) {
    res.statusCode = 503;
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({ error: 'Database is not configured.' }));
    return;
  }
  try {
    const url = new URL(req.url, 'http://localhost');
    const route = url.searchParams.get('route') || '';
    url.searchParams.delete('route');
    req.url = '/api/v1/' + route + (url.searchParams.size ? '?' + url.searchParams.toString() : '');
    const { default: app } = await import('../backend/dist/server.js');
    return app(req, res);
  } catch (error) {
    console.error('Application initialization failed', error.message);
    res.statusCode = 500;
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({ error: 'Unable to initialize the application.' }));
  }
};
