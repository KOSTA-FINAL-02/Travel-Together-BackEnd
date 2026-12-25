package com.traveltogether.course.service.impl;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.traveltogether.course.dto.response.GetDatedCourseResponseDto;
import com.traveltogether.course.repository.DatedCourseRepository;
import com.traveltogether.course.service.DatedCourseService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DatedCourseServiceImpl implements DatedCourseService {

	private final DatedCourseRepository datedCourseRepository;

	@Override
	@Transactional(readOnly = true)
	public List<GetDatedCourseResponseDto> getCoursesByDates(Collection<LocalDate> dates) {
		return datedCourseRepository.findAllWithPlacesByDateIn(dates).stream()
			.map(GetDatedCourseResponseDto::from)
			.toList();
	}
}
