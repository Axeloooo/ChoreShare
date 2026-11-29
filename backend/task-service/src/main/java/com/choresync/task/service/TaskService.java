package com.choresync.task.service;

import java.util.List;

import org.springframework.web.client.RestClientException;

import com.choresync.task.model.TaskEditMetadataRequest;
import com.choresync.task.model.TaskEditStatusRequest;
import com.choresync.task.model.TaskRequest;
import com.choresync.task.model.TaskResponse;

/*
 * callerId is the authenticated user (X-User-Id header set by the api-gateway).
 */
public interface TaskService {
  String extractErrorMessage(RestClientException e);

  TaskResponse createTask(String callerId, TaskRequest taskRequest);

  TaskResponse getTaskById(String callerId, String id);

  List<TaskResponse> getAllTasksByUserId(String callerId, String userId);

  List<TaskResponse> getAllTasksByHouseholdId(String callerId, String householdId);

  TaskResponse updateTask(String callerId, String id, TaskEditMetadataRequest taskRequest);

  TaskResponse updateTaskStatus(String callerId, String id, TaskEditStatusRequest taskRequest);

  void deleteTask(String callerId, String id);

  TaskResponse unassignTask(String callerId, String id, String userId);

  TaskResponse assignTask(String callerId, String id, String userId);
}
