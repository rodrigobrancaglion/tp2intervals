import {FormBuilder} from '@angular/forms';
import {ActivatedRoute, Router} from '@angular/router';
import {Subject, of, throwError} from 'rxjs';
import {ConfigurationClient} from 'integration/client/configuration.client';
import {ConfigData} from 'integration/config-data';
import {NotificationService} from 'integration/notification.service';
import {ConfigurationComponent} from './configuration.component';

describe('TrainerRoad connection test', () => {
  let component: ConfigurationComponent;
  let client: jasmine.SpyObj<ConfigurationClient>;

  beforeEach(() => {
    client = jasmine.createSpyObj<ConfigurationClient>('ConfigurationClient', ['getConfig', 'testTrainerRoadConnection']);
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

  it('tests the entered cookie and displays the account name', () => {
    client.testTrainerRoadConnection.and.returnValue(of({username: 'test-account'}));
    component.formGroup.controls['trainer-road.auth-cookie'].setValue('SharedTrainerRoadAuth=test');
    component.testTrainerRoadConnection();
    expect(client.testTrainerRoadConnection).toHaveBeenCalledOnceWith('SharedTrainerRoadAuth=test');
    expect(component.trainerRoadTestResult).toContain('test-account');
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
});
