import {FormBuilder} from '@angular/forms';
import {fakeAsync, TestBed, tick} from '@angular/core/testing';
import {ActivatedRoute, Router} from '@angular/router';
import {NoopAnimationsModule} from '@angular/platform-browser/animations';
import {Subject, of, throwError} from 'rxjs';
import {ConfigurationClient} from 'integration/client/configuration.client';
import {ConfigData} from 'integration/config-data';
import {NotificationService} from 'integration/notification.service';
import {ConfigurationComponent} from './configuration.component';

describe('Platform connection tests', () => {
  let component: ConfigurationComponent;
  let client: jasmine.SpyObj<ConfigurationClient>;

  beforeEach(() => {
    client = jasmine.createSpyObj<ConfigurationClient>('ConfigurationClient', ['getConfig', 'testTrainerRoadConnection', 'testTrainingPeaksConnection', 'testIntervalsConnection']);
    client.getConfig.and.returnValue(of(new ConfigData({})));
    component = new ConfigurationComponent(
      {} as Router,
      {queryParams: of({})} as ActivatedRoute,
      new FormBuilder(),
      client,
      {} as NotificationService,
    );
    component.ngOnInit();
  });

  describe('Connection button theme contrast', () => {
    const rgba = (color: string): number[] => {
      const values = color.match(/[\d.]+/g)?.map(Number) ?? [];
      return [values[0], values[1], values[2], values[3] ?? 1];
    };
    const blend = (foreground: number[], background: number[]): number[] =>
      foreground.slice(0, 3).map((value, i) => value * foreground[3] + background[i] * (1 - foreground[3]));
    const luminance = (color: number[]): number => {
      const linear = color.map(value => {
        const channel = value / 255;
        return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
      });
      return 0.2126 * linear[0] + 0.7152 * linear[1] + 0.0722 * linear[2];
    };

    it('keeps enabled and disabled button text readable in light and dark themes', async () => {
      const client = jasmine.createSpyObj<ConfigurationClient>('ConfigurationClient', ['getConfig']);
      client.getConfig.and.returnValue(of(new ConfigData({})));
      await TestBed.configureTestingModule({
        imports: [ConfigurationComponent, NoopAnimationsModule],
        providers: [
          {provide: ConfigurationClient, useValue: client},
          {provide: ActivatedRoute, useValue: {queryParams: of({})}},
          {provide: Router, useValue: {}},
          {provide: NotificationService, useValue: {}},
        ],
      }).compileComponents();
      const originalClass = document.documentElement.className;
      const fixture = TestBed.createComponent(ConfigurationComponent);
      try {
        fixture.detectChanges();
        const buttons = Array.from(fixture.nativeElement.querySelectorAll('button.connection-test')) as HTMLButtonElement[];
        expect(buttons.length).toBe(3);
        for (const theme of ['light-theme', 'dark-theme']) {
          document.documentElement.classList.remove('light-theme', 'dark-theme');
          document.documentElement.classList.add(theme);
          for (const enabled of [false, true]) {
            fixture.componentInstance.formGroup.patchValue({
              'intervals.api-key': enabled ? 'key' : '',
              'intervals.athlete-id': enabled ? 'i123' : '',
              'training-peaks.auth-cookie': enabled ? 'Production_tpAuth=test' : '',
              'trainer-road.auth-cookie': enabled ? 'SharedTrainerRoadAuth=test' : '',
            });
            fixture.detectChanges();
            for (const button of buttons) {
              expect(button.disabled).toBe(!enabled);
              const style = getComputedStyle(button);
              const card = getComputedStyle(button.closest('.precision-card')!);
              const background = blend(rgba(style.backgroundColor), rgba(card.backgroundColor));
              const text = rgba(style.color);
              text[3] *= Number(style.opacity);
              const foreground = blend(text, background);
              const values = [luminance(foreground), luminance(background)].sort((a, b) => b - a);
              expect((values[0] + 0.05) / (values[1] + 0.05))
                .withContext(`${theme}, ${enabled ? 'enabled' : 'disabled'}`)
                .toBeGreaterThanOrEqual(4.5);
            }
          }
        }
      } finally {
        fixture.destroy();
        document.documentElement.className = originalClass;
      }
    });

    it('shows an unsaved notice for each edited credential field', async () => {
      const client = jasmine.createSpyObj<ConfigurationClient>('ConfigurationClient', ['getConfig']);
      client.getConfig.and.returnValue(of(new ConfigData({})));
      await TestBed.configureTestingModule({
        imports: [ConfigurationComponent, NoopAnimationsModule],
        providers: [
          {provide: ConfigurationClient, useValue: client},
          {provide: ActivatedRoute, useValue: {queryParams: of({})}},
          {provide: Router, useValue: {}},
          {provide: NotificationService, useValue: {}},
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(ConfigurationComponent);
      try {
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelectorAll('.unsaved-notice').length).toBe(0);
        for (const [key, value] of [
          ['intervals.api-key', 'key'],
          ['intervals.athlete-id', 'i123'],
          ['training-peaks.auth-cookie', 'Production_tpAuth=test'],
          ['trainer-road.auth-cookie', 'SharedTrainerRoadAuth=test'],
        ]) {
          const input: HTMLInputElement = fixture.nativeElement.querySelector(`input[formControlName="${key}"]`);
          input.value = value;
          input.dispatchEvent(new Event('input'));
          fixture.detectChanges();
          const notice = input.closest('.precision-card')?.querySelector('.unsaved-notice');
          expect(notice?.textContent).toContain('Not saved. Select Save Configuration');
          fixture.componentInstance.formGroup.controls[key].markAsPristine();
          fixture.detectChanges();
          expect(fixture.nativeElement.querySelectorAll('.unsaved-notice').length).toBe(0);
        }
      } finally {
        fixture.destroy();
      }
    });

    it('disables all connection tests until the saved configuration loads', async () => {
      const config = new Subject<ConfigData>();
      const client = jasmine.createSpyObj<ConfigurationClient>('ConfigurationClient',
        ['getConfig', 'testTrainerRoadConnection', 'testTrainingPeaksConnection', 'testIntervalsConnection']);
      client.getConfig.and.returnValue(config);
      client.testTrainerRoadConnection.and.returnValue(of({username: 'saved-trainer'}));
      client.testTrainingPeaksConnection.and.returnValue(of({username: 'saved-peaks'}));
      client.testIntervalsConnection.and.returnValue(of({username: 'saved-athlete'}));
      await TestBed.configureTestingModule({
        imports: [ConfigurationComponent, NoopAnimationsModule],
        providers: [
          {provide: ConfigurationClient, useValue: client},
          {provide: ActivatedRoute, useValue: {queryParams: of({})}},
          {provide: Router, useValue: {}},
          {provide: NotificationService, useValue: {}},
        ],
      }).compileComponents();
      const fixture = TestBed.createComponent(ConfigurationComponent);
      try {
        fixture.detectChanges();
        fixture.componentInstance.formGroup.patchValue({
          'intervals.api-key': 'pending-key',
          'intervals.athlete-id': 'i123',
          'training-peaks.auth-cookie': 'Production_tpAuth=pending',
          'trainer-road.auth-cookie': 'SharedTrainerRoadAuth=pending',
        });
        fixture.detectChanges();
        const buttons = Array.from(fixture.nativeElement.querySelectorAll('button.connection-test')) as HTMLButtonElement[];
        expect(buttons.length).toBe(3);
        buttons.forEach(button => {
          expect(button.disabled).toBeTrue();
          button.click();
        });
        expect(client.testTrainerRoadConnection).not.toHaveBeenCalled();
        expect(client.testTrainingPeaksConnection).not.toHaveBeenCalled();
        expect(client.testIntervalsConnection).not.toHaveBeenCalled();

        config.next(new ConfigData({
          'intervals.api-key': 'saved-key',
          'intervals.athlete-id': 'i456',
          'training-peaks.auth-cookie': 'Production_tpAuth=saved',
          'trainer-road.auth-cookie': 'SharedTrainerRoadAuth=saved',
        }));
        fixture.detectChanges();
        expect(client.testTrainerRoadConnection).toHaveBeenCalledOnceWith('SharedTrainerRoadAuth=saved');
        expect(client.testTrainingPeaksConnection).toHaveBeenCalledOnceWith('Production_tpAuth=saved');
        expect(client.testIntervalsConnection).toHaveBeenCalledOnceWith('saved-key', 'i456');
        expect(fixture.componentInstance.trainerRoadTestResult).toBe('Username: saved-trainer');
        buttons.forEach(button => expect(button.disabled).toBeFalse());
      } finally {
        fixture.destroy();
      }
    });
  });

  afterEach(() => component.ngOnDestroy());

  it('tests the entered cookie and displays the account name', () => {
    client.testTrainerRoadConnection.and.returnValue(of({username: 'test-account'}));
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=test');
    component.testTrainerRoadConnection();
    expect(client.testTrainerRoadConnection).toHaveBeenCalledOnceWith('SharedTrainerRoadAuth=test');
    expect(component.trainerRoadTestResult).toBe('Username: test-account');
  });

  it('ignores a response after the entered cookie changes', () => {
    const response = new Subject<{username: string}>();
    client.testTrainerRoadConnection.and.returnValue(response);
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=first');
    component.testTrainerRoadConnection();
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=second');
    response.next({username: 'old-account'});
    expect(component.trainerRoadTestResult).toBeNull();
    expect(component.trainerRoadTestInProgress).toBeFalse();
  });

  it('reports a failed connection test without displaying an account', () => {
    client.testTrainerRoadConnection.and.returnValue(throwError(() => new Error('test failure')));
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=test');
    component.testTrainerRoadConnection();
    expect(component.trainerRoadTestResult).toContain('Connection failed');
    expect(component.trainerRoadTestInProgress).toBeFalse();
  });

  it('automatically checks a new TrainingPeaks cookie and ignores a stale result', fakeAsync(() => {
    const response = new Subject<{username: string}>();
    client.testTrainingPeaksConnection.and.returnValue(response);
    component.formGroup.controls['training-peaks.auth-cookie'].setValue('Production_tpAuth=first');
    tick(800);
    expect(client.testTrainingPeaksConnection).toHaveBeenCalledOnceWith('Production_tpAuth=first');
    component.formGroup.controls['training-peaks.auth-cookie'].setValue('Production_tpAuth=second');
    response.next({username: 'old-account'});
    expect(component.trainingPeaksTestResult).toBeNull();
    response.complete();
    component.ngOnDestroy();
  }));

  it('checks saved cookies when configuration is loaded', () => {
    client.getConfig.and.returnValue(of(new ConfigData({
      'trainer-road.auth-cookie': 'SharedTrainerRoadAuth=saved',
      'training-peaks.auth-cookie': 'Production_tpAuth=saved',
    })));
    client.testTrainerRoadConnection.and.returnValue(of({username: 'trainer'}));
    client.testTrainingPeaksConnection.and.returnValue(of({username: 'peaks'}));
    component.ngOnInit();
    expect(component.trainerRoadTestResult).toBe('Username: trainer');
    expect(component.trainingPeaksTestResult).toBe('Username: peaks');
  });

  it('does not repeat a manual test after the automatic-check delay', fakeAsync(() => {
    client.testTrainerRoadConnection.and.returnValue(of({username: 'trainer'}));
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=test');
    component.testTrainerRoadConnection();
    tick(800);
    expect(client.testTrainerRoadConnection).toHaveBeenCalledTimes(1);
  }));

  it('checks both entered Intervals credentials and ignores a stale result', fakeAsync(() => {
    const response = new Subject<{username: string}>();
    client.testIntervalsConnection.and.returnValue(response);
    component.formGroup.controls['intervals.api-key'].setValue('key');
    tick(800);
    expect(client.testIntervalsConnection).not.toHaveBeenCalled();
    component.formGroup.controls['intervals.athlete-id'].setValue('i123');
    tick(800);
    expect(client.testIntervalsConnection).toHaveBeenCalledOnceWith('key', 'i123');
    component.formGroup.controls['intervals.api-key'].setValue('new-key');
    response.next({username: 'old-athlete'});
    expect(component.intervalsTestResult).toBeNull();
    component.ngOnDestroy();
  }));

  it('displays the Intervals athlete name for saved credentials', () => {
    client.getConfig.and.returnValue(of(new ConfigData({
      'intervals.api-key': 'key',
      'intervals.athlete-id': 'i123',
    })));
    client.testIntervalsConnection.and.returnValue(of({username: 'Test athlete'}));
    component.ngOnInit();
    expect(component.intervalsTestResult).toBe('Profile name: Test athlete');
  });

  it('reports an Intervals connection failure', () => {
    client.testIntervalsConnection.and.returnValue(throwError(() => new Error('test failure')));
    component.formGroup.controls['intervals.api-key'].setValue('key');
    component.formGroup.controls['intervals.athlete-id'].setValue('i123');
    component.testIntervalsConnection();
    expect(component.intervalsTestResult).toContain('Connection failed');
  });
});
