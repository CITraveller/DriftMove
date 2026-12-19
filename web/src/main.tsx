import React from 'react';
import { createRoot } from 'react-dom/client';
import { flushSync } from 'react-dom';
import { HashRouter, Routes, Route } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { start } from './surface.js';

const root = createRoot(document.getElementById('app')!);
const queryClient = new QueryClient();

function Surface({ html }: { html: string }) {
  return <div dangerouslySetInnerHTML={{ __html: html }} />;
}

start((html: string) => {
  flushSync(() => root.render(
    <QueryClientProvider client={queryClient}>
      <HashRouter>
        <Routes><Route path="*" element={<Surface html={html} />} /></Routes>
      </HashRouter>
    </QueryClientProvider>
  ));
});
