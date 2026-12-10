package com.example.demo.Controllers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.entity.Course;
import com.example.demo.entity.CourseModule;
import com.example.demo.repository.CourseModuleRepository;
import com.example.demo.repository.CourseRepository;

import jakarta.servlet.http.HttpSession;

@Controller
public class TeacherModuleController {

	@Autowired
	private CourseRepository courseRepo;

	@Autowired
	private CourseModuleRepository moduleRepo;

	private static boolean ownsCourse(Course course, HttpSession session) {
		Integer teacherId = (Integer) session.getAttribute("teacherId");
		return teacherId != null && course != null && course.getTeacher() != null
				&& teacherId.equals(course.getTeacher().getTeacherId());
	}

	/** Returns the module only if its course belongs to the logged-in teacher, otherwise null. */
	private CourseModule ownedModule(Integer moduleId, HttpSession session) {
		if (moduleId == null) {
			return null;
		}
		CourseModule module = moduleRepo.findById(moduleId).orElse(null);
		return module != null && ownsCourse(module.getCourse(), session) ? module : null;
	}

	// ADD MODULE
	@Transactional
	@PostMapping("/teacher/module/add")
	public String addModule(@RequestParam Integer courseId, @RequestParam String title, RedirectAttributes ra,
			HttpSession session) {
		Course course = courseRepo.findById(courseId).orElse(null);
		if (!ownsCourse(course, session)) {
			return "redirect:/teacher-course";
		}

		CourseModule module = new CourseModule();
		module.setTitle(title);
		module.setCourse(course);

		// SET POSITION
		int position = course.getModules().size() + 1;
		module.setPosition(position);

		moduleRepo.save(module);

		ra.addFlashAttribute("success", "Module added successfully");
		return "redirect:/teacher-creates-course?courseId=" + courseId + "&openModule=" + module.getModuleId()
				+ "&msg=module_added" + "#module-" + module.getModuleId();
	}

	// UPDATE MODULE
	@PostMapping("/teacher/module/update")
	public String updateModule(@RequestParam Integer moduleId, @RequestParam String title, RedirectAttributes ra,
			HttpSession session) {
		CourseModule module = ownedModule(moduleId, session);
		if (module == null) {
			return "redirect:/teacher-course";
		}

		module.setTitle(title);
		moduleRepo.save(module);

		ra.addFlashAttribute("success", "Module updated successfully");
		return "redirect:/teacher-creates-course?courseId=" + module.getCourse().getCourseId() + "&openModule="
				+ module.getModuleId() + "&msg=module_updated" + "#module-" + module.getModuleId();
	}

	// DELETE MODULE
	@PostMapping("/teacher/module/delete")
	public String deleteModule(@RequestParam Integer moduleId, RedirectAttributes ra, HttpSession session) {
		CourseModule module = ownedModule(moduleId, session);
		if (module == null) {
			return "redirect:/teacher-course";
		}

		Integer courseId = module.getCourse().getCourseId();
		moduleRepo.delete(module);

		ra.addFlashAttribute("success", "Module deleted");

		return "redirect:/teacher-creates-course?courseId=" + courseId + "&msg=module_deleted";
	}
}
