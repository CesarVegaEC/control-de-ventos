'use strict';
(() => {
 const key='sheliak-theme';
 let theme='light';
 try{if(localStorage.getItem(key)==='dark')theme='dark'}catch{}
 // Aplicar antes de cargar los estilos para evitar un destello del tema claro.
 const apply=()=>{document.documentElement.dataset.theme=theme};
 apply();
 document.addEventListener('DOMContentLoaded',()=>{
  const button=document.querySelector('#theme-toggle');
  if(!button)return;
  const update=()=>{
   button.textContent=theme==='dark'?'Tema claro':'Tema oscuro';
   button.setAttribute('aria-label',theme==='dark'?'Activar tema claro':'Activar tema oscuro');
   button.title=theme==='dark'?'Tema actual: oscuro':'Tema actual: claro';
  };
  button.addEventListener('click',()=>{
   theme=theme==='dark'?'light':'dark';apply();
   try{localStorage.setItem(key,theme)}catch{}
   update();
  });
  update();
 });
})();
