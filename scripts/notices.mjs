// Share one source of release notes between GitHub and the offline app.
export function notices(markdown, currentVersion) {
  const sections=markdown.replace(/\r/g,'').split(/^## v/m).slice(1);
  const entries=sections.map(section=>{
    const [heading,...lines]=section.split('\n');
    const version=heading.split(' ')[0];
    const body=lines.filter(line=>line.startsWith('- ')).map(line=>line.slice(2).trim());
    if(!/^\d+\.\d+\.\d+$/.test(version) || !body.length)throw Error('Invalid release notes: '+heading);
    return {version,body};
  });
  if(!entries.length || entries[0].version!==currentVersion)
    throw Error('Add current version to CHANGELOG.md before building');
  return entries;
}
