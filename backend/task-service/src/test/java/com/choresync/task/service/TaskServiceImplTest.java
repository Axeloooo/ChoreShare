package com.choresync.task.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;
import org.springframework.web.client.RestClientException;

import com.choresync.task.entity.Frequency;
import com.choresync.task.entity.Status;
import com.choresync.task.entity.Tag;
import com.choresync.task.entity.Task;
import com.choresync.task.exception.TaskInternalCommunicationException;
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

public class TaskServiceImplTest {

  private static final String ME = "user1";
  private static final String INTRUDER = "intruder";
  private static final String HOUSEHOLD = "household1";

  @Mock
  private TaskRepository taskRepository;

  @Mock
  private MembershipChecker membershipChecker;

  @InjectMocks
  private TaskServiceImpl taskService;

  private Task task;
  private TaskRequest taskRequest;
  private TaskEditMetadataRequest editRequest;

  @BeforeEach
  public void setUp() {
    MockitoAnnotations.openMocks(this);

    taskRequest = TaskRequest.builder()
        .title("Test Task")
        .description("This is a test task")
        .status("PENDING")
        .frequency("EVERYDAY")
        .tag("GENERAL")
        .userId(ME)
        .householdId(HOUSEHOLD)
        .build();

    task = Task.builder()
        .id("task1")
        .title("Test Task")
        .description("This is a test task")
        .status(Status.PENDING)
        .frequency(Frequency.EVERYDAY)
        .tag(Tag.GENERAL)
        .userId(null)
        .householdId(HOUSEHOLD)
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    editRequest = TaskEditMetadataRequest.builder()
        .title("Updated")
        .description("Updated description")
        .frequency("ONCE_A_WEEK")
        .tag("GENERAL")
        .build();

    doThrow(new TaskUnforbiddenActionException("not a member")).when(membershipChecker)
        .requireMember(INTRUDER, HOUSEHOLD);

    when(taskRepository.save(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  // --- create ---

  @Description("Create task with invalid body")
  @Test
  public void testCreateTaskWithInvalidBody() {
    assertThrows(TaskInvalidBodyException.class, () -> taskService.createTask(ME, TaskRequest.builder().build()));
  }

  @Description("Create task success for a household member")
  @Test
  public void testCreateTaskSuccess() {
    TaskResponse response = taskService.createTask(ME, taskRequest);

    assertNotNull(response);
    assertEquals("Test Task", response.getTitle());
    assertEquals(HOUSEHOLD, response.getHouseholdId());
    assertEquals("PENDING", response.getStatus());
    assertNull(response.getUserId());
    verify(membershipChecker).requireMember(ME, HOUSEHOLD);
  }

  @Description("Cannot create a task in someone else's household")
  @Test
  public void testCreateTaskInForeignHousehold() {
    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.createTask(INTRUDER, taskRequest));
    verify(taskRepository, never()).save(any());
  }

  @Description("Create task when the membership check cannot reach userhousehold-service")
  @Test
  public void testCreateTaskWithInternalCommunicationException() {
    doThrow(new TaskInternalCommunicationException("down")).when(membershipChecker).requireMember(ME, HOUSEHOLD);

    assertThrows(TaskInternalCommunicationException.class, () -> taskService.createTask(ME, taskRequest));
  }

  // --- read ---

  @Description("Get task by id with invalid param")
  @Test
  public void testGetTaskByIdWithInvalidParam() {
    assertThrows(TaskInvalidParamException.class, () -> taskService.getTaskById(ME, null));
  }

  @Description("Get task by id with task not found")
  @Test
  public void testGetTaskByIdWithTaskNotFound() {
    when(taskRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(TaskNotFoundException.class, () -> taskService.getTaskById(ME, "task1"));
  }

  @Description("Get task by id success")
  @Test
  public void testGetTaskByIdSuccess() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertEquals("task1", taskService.getTaskById(ME, "task1").getId());
  }

  @Description("Cannot read a task from someone else's household")
  @Test
  public void testGetTaskByIdAsNonMember() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.getTaskById(INTRUDER, "task1"));
  }

  @Description("Get the caller's own tasks")
  @Test
  public void testGetAllTasksByUserIdSuccess() {
    task.setUserId(ME);
    when(taskRepository.findByUserId(ME)).thenReturn(Arrays.asList(task));

    List<TaskResponse> response = taskService.getAllTasksByUserId(ME, ME);

    assertEquals(1, response.size());
  }

  @Description("Cannot list another user's tasks")
  @Test
  public void testGetAllTasksByUserIdForAnotherUser() {
    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.getAllTasksByUserId(INTRUDER, ME));
    verify(taskRepository, never()).findByUserId(anyString());
  }

  @Description("Get all tasks by user id with invalid param")
  @Test
  public void testGetAllTasksByUserIdWithInvalidParam() {
    assertThrows(TaskInvalidParamException.class, () -> taskService.getAllTasksByUserId(ME, null));
  }

  @Description("Get household tasks success")
  @Test
  public void testGetAllTasksByHouseholdIdSuccess() {
    when(taskRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(task, task));

    assertEquals(2, taskService.getAllTasksByHouseholdId(ME, HOUSEHOLD).size());
  }

  @Description("Cannot list another household's tasks")
  @Test
  public void testGetAllTasksByHouseholdIdAsNonMember() {
    assertThrows(TaskUnforbiddenActionException.class,
        () -> taskService.getAllTasksByHouseholdId(INTRUDER, HOUSEHOLD));
    verify(taskRepository, never()).findByHouseholdId(anyString());
  }

  @Description("Get all tasks by household id with invalid param")
  @Test
  public void testGetAllTasksByHouseholdIdWithInvalidParam() {
    assertThrows(TaskInvalidParamException.class, () -> taskService.getAllTasksByHouseholdId(ME, null));
  }

  // --- update / delete ---

  @Description("Update task with invalid body")
  @Test
  public void testUpdateTaskWithInvalidBody() {
    assertThrows(TaskInvalidBodyException.class,
        () -> taskService.updateTask(ME, "task1", TaskEditMetadataRequest.builder().build()));
  }

  @Description("Update task success")
  @Test
  public void testUpdateTaskSuccess() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    TaskResponse response = taskService.updateTask(ME, "task1", editRequest);

    assertEquals("Updated", response.getTitle());
    assertEquals("ONCE_A_WEEK", response.getFrequency());
  }

  @Description("Cannot update a task from someone else's household")
  @Test
  public void testUpdateTaskAsNonMember() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.updateTask(INTRUDER, "task1", editRequest));
    verify(taskRepository, never()).save(any());
  }

  @Description("Delete task success")
  @Test
  public void testDeleteTaskSuccess() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    taskService.deleteTask(ME, "task1");

    verify(taskRepository, times(1)).deleteById("task1");
  }

  @Description("Delete task not found")
  @Test
  public void testDeleteTaskWithTaskNotFound() {
    when(taskRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(TaskNotFoundException.class, () -> taskService.deleteTask(ME, "task1"));
  }

  @Description("Cannot delete a task from someone else's household")
  @Test
  public void testDeleteTaskAsNonMember() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.deleteTask(INTRUDER, "task1"));
    verify(taskRepository, never()).deleteById(anyString());
  }

  // --- assign / unassign / status ---

  @Description("Assign an unassigned task to yourself")
  @Test
  public void testAssignTaskSuccess() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertEquals(ME, taskService.assignTask(ME, "task1", ME).getUserId());
  }

  @Description("Cannot assign a task to someone else")
  @Test
  public void testAssignTaskToAnotherUser() {
    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.assignTask(INTRUDER, "task1", ME));
    verify(taskRepository, never()).save(any());
  }

  @Description("Cannot assign yourself a task from another household")
  @Test
  public void testAssignTaskAsNonMember() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.assignTask(INTRUDER, "task1", INTRUDER));
    verify(taskRepository, never()).save(any());
  }

  @Description("Cannot assign a task that is already assigned")
  @Test
  public void testAssignTaskAlreadyAssigned() {
    task.setUserId("someoneElse");
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.assignTask(ME, "task1", ME));
  }

  @Description("Assign task with invalid param")
  @Test
  public void testAssignTaskWithInvalidParam() {
    assertThrows(TaskInvalidParamException.class, () -> taskService.assignTask(ME, null, ME));
  }

  @Description("Unassign your own task")
  @Test
  public void testUnassignTaskSuccess() {
    task.setUserId(ME);
    task.setStatus(Status.COMPLETED);
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    TaskResponse response = taskService.unassignTask(ME, "task1", ME);

    assertNull(response.getUserId());
    assertEquals("PENDING", response.getStatus());
  }

  @Description("Cannot unassign someone else's task")
  @Test
  public void testUnassignTaskOfAnotherUser() {
    task.setUserId(ME);

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.unassignTask(INTRUDER, "task1", ME));
    verify(taskRepository, never()).save(any());
  }

  @Description("Unassigning an unassigned task is forbidden, not a NullPointerException")
  @Test
  public void testUnassignUnassignedTask() {
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.unassignTask(ME, "task1", ME));
  }

  @Description("Update the status of your own task")
  @Test
  public void testUpdateTaskStatusSuccess() {
    task.setUserId(ME);
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    TaskResponse response = taskService.updateTaskStatus(ME, "task1",
        TaskEditStatusRequest.builder().status("COMPLETED").userId(ME).build());

    assertEquals("COMPLETED", response.getStatus());
  }

  @Description("Spoofing userId in the body does not allow changing someone else's task status")
  @Test
  public void testUpdateTaskStatusWithSpoofedUserId() {
    task.setUserId(ME);
    when(taskRepository.findById("task1")).thenReturn(Optional.of(task));

    assertThrows(TaskUnforbiddenActionException.class, () -> taskService.updateTaskStatus(INTRUDER, "task1",
        TaskEditStatusRequest.builder().status("COMPLETED").userId(ME).build()));
    verify(taskRepository, never()).save(any());
  }

  @Description("Update task status with invalid body")
  @Test
  public void testUpdateTaskStatusWithInvalidBody() {
    assertThrows(TaskInvalidBodyException.class,
        () -> taskService.updateTaskStatus(ME, "task1", TaskEditStatusRequest.builder().build()));
  }

  @Description("extractErrorMessage pulls the message out of a JSON error body")
  @Test
  public void testExtractErrorMessage() {
    assertEquals("boom", taskService.extractErrorMessage(new RestClientException("500: {\"message\":\"boom\"}")));
  }
}
