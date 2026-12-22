import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { App } from './app';
import { routes } from './app.routes';
import { MapPage } from './map/map-page';

describe('App shell', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
  });

  it('renders the map page inside the shell at the root address', async () => {
    const fixture = TestBed.createComponent(App);

    await TestBed.inject(Router).navigateByUrl('/');
    await fixture.whenStable();

    const shell = fixture.nativeElement as HTMLElement;
    expect(shell.querySelector('app-map-page h1')?.textContent).toBe('Jakość powietrza w Polsce');
  });

  it('redirects an unknown address to the map page', async () => {
    const harness = await RouterTestingHarness.create();

    await harness.navigateByUrl('/nie-ma-takiej-strony', MapPage);

    expect(TestBed.inject(Router).url).toBe('/');
  });
});
