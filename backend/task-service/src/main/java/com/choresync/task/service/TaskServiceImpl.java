package com.choresync.task.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.choresync.task.entity.Frequency;
import com.choresync.task.entity.Status;
import com.choresync.task.entity.Tag;
import com.choresync.task.entity.Task;
import com.choresync.task.exception.TaskInvalidBodyException;
import com.choresync.task.exception.TaskInvalidParamException;
import com.choresync.task.exception.TaskNotFoundException;
import com.choresync.task.exception.TaskUnforbiddenActionException;
import com.choresync.task.model.TaskEditMetadataRequest;
import com.choresync.task.model.TaskEditStatusRequest;
import com.choresync.task.model.TaskRequest;
import com.choresync.task.model.TaskResponse;
import com.choresync.task.repository.TaskRepository;
import com.choresync.task.security.MembershipChecker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/*
 * Every operation is scoped to the caller: household tasks can only be read or
 * changed by members of that household, and assigning, unassigning or
 * completing a task can only be done by the user it concerns.
 */
@Service
public class TaskServiceImpl implements TaskService {
  @Autowired
  private TaskRepository taskRepository;

  @Autowired
  private MembershipChecker membershipChecker;

  /*
   * Extracts the error message from a RestClientException
   * 
   * @param e
   * 
   * @return String
   */
  @Override
  public String extractErrorMessage(RestClientException e) {
    String rawMessage = e.getMessage();

    try {
      String jsonSubstring = rawMessage.substring(rawMessage.indexOf("{"), rawMessage.lastIndexOf("}") + 1);

      ObjectMapper objectMapper = new ObjectMapper();
      JsonNode rootNode = objectMapper.readTree(jsonSubstring);

      if (rootNode.has("message")) {
        return rootNode.get("message").asText();
      }
    } catch (JsonProcessingException ex) {
      System.out.println("Error parsing JSON from exception message: " + ex.getMessage());
    } catch (StringIndexOutOfBoundsException ex) {
      System.out.println("Error extracting JSON substring from exception message: " + ex.getMessage());
    }
    return rawMessage;
  }

  private Task findTask(String id) {
    if (id == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }
    return taskRepository.findById(id).orElseThrow(() -> new TaskNotFoundException("Task not found"));
  }

  private void requireSelf(String callerId, String userId) {
    if (callerId == null || !callerId.equals(userId)) {
      throw new TaskUnforbiddenActionException("User not allowed to perform this action");
    }
  }

  private static TaskResponse toResponse(Task task) {
    return TaskResponse.builder()
        .id(task.getId())
        .title(task.getTitle())
        .householdId(task.getHouseholdId())
        .description(task.getDescription())
        .status(task.getStatus().name())
        .frequency(task.getFrequency().name())
        .tag(task.getTag().name())
        .userId(task.getUserId())
        .createdAt(task.getCreatedAt())
        .updatedAt(task.getUpdatedAt())
        .build();
  }

  private static List<TaskResponse> toResponses(List<Task> tasks) {
    List<TaskResponse> taskResponses = new ArrayList<>();
    for (Task task : tasks) {
      taskResponses.add(toResponse(task));
    }
    return taskResponses;
  }

  /*
   * Creates a new task in a household the caller belongs to.
   * 
   * @throws TaskInvalidBodyException
   * 
   * @throws TaskUnforbiddenActionException
   * 
   * @throws TaskInternalCommunicationException
   */
  @Override
  public TaskResponse createTask(String callerId, TaskRequest taskRequest) {
    if (taskRequest.getTitle() == null || taskRequest.getHouseholdId() == null || taskRequest.getFrequency() == null
        || taskRequest.getTag() == null || taskRequest.getUserId() == null || taskRequest.getStatus() == null) {
      throw new TaskInvalidBodyException("Invalid request body");
    }

    membershipChecker.requireMember(callerId, taskRequest.getHouseholdId());

    Task task = Task.builder()
        .title(taskRequest.getTitle())
        .householdId(taskRequest.getHouseholdId())
        .description(taskRequest.getDescription())
        .status(Status.PENDING)
        .frequency(Frequency.valueOf(taskRequest.getFrequency()))
        .tag(Tag.valueOf(taskRequest.getTag()))
        .userId(null)
        .build();

    return toResponse(taskRepository.save(task));
  }

  /*
   * Retrieves a task by its ID; the caller must be a member of its household.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public TaskResponse getTaskById(String callerId, String id) {
    Task task = findTask(id);
    membershipChecker.requireMember(callerId, task.getHouseholdId());
    return toResponse(task);
  }

  /*
   * Retrieves the caller's own assigned tasks.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public List<TaskResponse> getAllTasksByUserId(String callerId, String userId) {
    if (userId == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    requireSelf(callerId, userId);

    // Tasks stay assigned after their assignee leaves a household; only list the
    // ones in households the user still belongs to.
    Map<String, Boolean> stillMember = new HashMap<>();
    List<Task> tasks = new ArrayList<>();
    for (Task task : taskRepository.findByUserId(userId)) {
      if (stillMember.computeIfAbsent(task.getHouseholdId(), h -> membershipChecker.isMember(userId, h))) {
        tasks.add(task);
      }
    }

    return toResponses(tasks);
  }

  /*
   * Retrieves all tasks of a household the caller belongs to.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public List<TaskResponse> getAllTasksByHouseholdId(String callerId, String householdId) {
    if (householdId == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    membershipChecker.requireMember(callerId, householdId);

    return toResponses(taskRepository.findByHouseholdId(householdId));
  }

  /*
   * Updates a task's details; any member of its household may do this.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskInvalidBodyException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public TaskResponse updateTask(String callerId, String id, TaskEditMetadataRequest taskRequest) {
    if (id == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    if (taskRequest.getTitle() == null || taskRequest.getFrequency() == null || taskRequest.getTag() == null) {
      throw new TaskInvalidBodyException("Invalid request body");
    }

    Task task = findTask(id);
    membershipChecker.requireMember(callerId, task.getHouseholdId());

    task.setTitle(taskRequest.getTitle());
    task.setDescription(taskRequest.getDescription());
    task.setFrequency(Frequency.valueOf(taskRequest.getFrequency()));
    task.setTag(Tag.valueOf(taskRequest.getTag()));

    return toResponse(taskRepository.save(task));
  }

  /*
   * Updates a task's status; only the user the task is assigned to, while still
   * a member of its household, may do this.
   * The acting user is the caller, not the userId in the request body.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskInvalidBodyException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public TaskResponse updateTaskStatus(String callerId, String id, TaskEditStatusRequest taskRequest) {
    if (id == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    if (taskRequest.getStatus() == null) {
      throw new TaskInvalidBodyException("Invalid request body");
    }

    Task task = findTask(id);

    if (callerId == null || !Objects.equals(task.getUserId(), callerId)) {
      throw new TaskUnforbiddenActionException("User not allowed to perform this action");
    }
    // Former members keep the assignment but lose the right to act on it.
    membershipChecker.requireMember(callerId, task.getHouseholdId());

    task.setStatus(Status.valueOf(taskRequest.getStatus()));

    return toResponse(taskRepository.save(task));
  }

  /*
   * Deletes a task; any member of its household may do this.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public void deleteTask(String callerId, String id) {
    Task task = findTask(id);
    membershipChecker.requireMember(callerId, task.getHouseholdId());
    taskRepository.deleteById(id);
  }

  /*
   * Unassigns a task from the caller, or from a former member of its household
   * when the caller is a current member.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public TaskResponse unassignTask(String callerId, String id, String userId) {
    if (id == null || userId == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    if (callerId == null) {
      throw new TaskUnforbiddenActionException("User not allowed to perform this action");
    }

    Task task = findTask(id);

    if (!Objects.equals(task.getUserId(), userId)) {
      throw new TaskUnforbiddenActionException("User not allowed to perform this action");
    }

    if (!callerId.equals(userId)) {
      // Another member may free a task whose assignee has left the household;
      // otherwise it would stay assigned to someone who can no longer do it.
      membershipChecker.requireMember(callerId, task.getHouseholdId());
      if (membershipChecker.isMember(userId, task.getHouseholdId())) {
        throw new TaskUnforbiddenActionException("User not allowed to perform this action");
      }
    }

    task.setUserId(null);
    task.setStatus(Status.PENDING);

    return toResponse(taskRepository.save(task));
  }

  /*
   * Assigns an unassigned task in one of the caller's households to the caller.
   * 
   * @throws TaskInvalidParamException
   * 
   * @throws TaskNotFoundException
   * 
   * @throws TaskUnforbiddenActionException
   */
  @Override
  public TaskResponse assignTask(String callerId, String id, String userId) {
    if (userId == null || id == null) {
      throw new TaskInvalidParamException("Invalid request parameter");
    }

    requireSelf(callerId, userId);

    Task task = findTask(id);
    membershipChecker.requireMember(callerId, task.getHouseholdId());

    if (task.getUserId() != null) {
      throw new TaskUnforbiddenActionException("Task already assigned");
    }

    task.setUserId(userId);

    return toResponse(taskRepository.save(task));
  }
}
